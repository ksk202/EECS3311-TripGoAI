package com.tripgoai;

import java.time.Duration;
import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.ContextKey;
import io.opentelemetry.context.Scope;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import org.json.JSONArray;
import org.json.JSONObject;

/** Owns the exporter and trace context for a single KUMA Input. */
final class EvalTrace implements AutoCloseable {
    private static final ContextKey<Tracer> STEP_TRACER = ContextKey.named("tripgoai-eval-tracer");
    private static final String OTLP = "OTEL_EXPORTER_OTLP_TRACES_";
    private static final String AUTHORIZATION_PREFIX = "Authorization=Bearer ";
    private static final String OPERATION = "gen_ai.operation.name";

    private final CheckedExporter exporter;
    private final SdkTracerProvider provider;
    private final OtlpAcknowledgments acknowledgments;

    private EvalTrace(CheckedExporter exporter, OtlpAcknowledgments acknowledgments) {
        this.exporter = exporter;
        this.acknowledgments = acknowledgments;
        this.provider = exporter == null ? null : SdkTracerProvider.builder()
                .addSpanProcessor(BatchSpanProcessor.builder(exporter).build())
                .build();
    }

    static EvalTrace fromSettings(JSONObject settings) {
        try {
            String protocol = settings.getString(OTLP + "PROTOCOL");
            String headers = settings.getString(OTLP + "HEADERS");
            if (!protocol.equals("http/protobuf") || !headers.startsWith(AUTHORIZATION_PREFIX)
                    || headers.substring(AUTHORIZATION_PREFIX.length()).isBlank()) {
                throw new IllegalArgumentException("Invalid course OTLP settings");
            }

            OtlpAcknowledgments acknowledgments = new OtlpAcknowledgments();
            SpanExporter delegate = OtlpHttpSpanExporter.builder()
                    .setComponentLoader(acknowledgments)
                    .setEndpoint(settings.getString(OTLP + "ENDPOINT"))
                    .addHeader("Authorization", headers.substring("Authorization=".length()))
                    .setTimeout(Duration.ofSeconds(3))
                    .build();
            return new EvalTrace(new CheckedExporter(delegate), acknowledgments);
        } catch (RuntimeException error) {
            System.err.println("Trace setup failed for this Input. Continuing with TripGoAI.");
            return new EvalTrace(null, null);
        }
    }

    String invokeAgent(Supplier<String> action) {
        if (provider == null) {
            return action.get();
        }
        Tracer tracer = provider.get("com.tripgoai.eval");
        Span invocation = tracer.spanBuilder("invoke_agent TripGoAI")
                .setAttribute(OPERATION, "invoke_agent")
                .startSpan();
        try (Scope ignored = Context.current().with(STEP_TRACER, tracer)
                .with(invocation).makeCurrent()) {
            String answer = action.get();
            invocation.setStatus(StatusCode.OK);
            return answer;
        } catch (RuntimeException error) {
            invocation.setStatus(StatusCode.ERROR);
            throw error;
        } finally {
            invocation.end();
        }
    }

    static String observeModel(String model, String requestJson, Supplier<String> exchange) {
        Tracer tracer = Context.current().get(STEP_TRACER);
        if (tracer == null) {
            return exchange.get();
        }
        Span modelCall = tracer.spanBuilder("chat " + model)
                .setSpanKind(SpanKind.CLIENT)
                .setAttribute(OPERATION, "chat")
                .setAttribute("gen_ai.provider.name", "openai")
                .setAttribute("gen_ai.request.model", model)
                .startSpan();
        try (Scope ignored = modelCall.makeCurrent()) {
            // The adapter passes the exact JSON used as the HTTP body. Authentication
            // remains on the HTTP request and never reaches this observer.
            JSONArray messages = new JSONObject(requestJson).getJSONArray("messages");
            modelCall.setAttribute("gen_ai.input.messages", messages.toString());
            String answer = exchange.get();
            JSONArray reply = new JSONArray().put(new JSONObject()
                    .put("role", "assistant").put("content", answer));
            modelCall.setAttribute("gen_ai.output.messages", reply.toString());
            modelCall.setStatus(StatusCode.OK);
            return answer;
        } catch (RuntimeException error) {
            modelCall.setStatus(StatusCode.ERROR);
            throw error;
        } finally {
            modelCall.end();
        }
    }

    static TravelTool.Execution observeTool(String toolName, int inputLength,
                                            Supplier<TravelTool.Execution> execute) {
        Tracer tracer = Context.current().get(STEP_TRACER);
        if (tracer == null) {
            return execute.get();
        }

        Span call = tracer.spanBuilder("execute_tool " + toolName)
                .setAttribute(OPERATION, "execute_tool")
                .setAttribute("gen_ai.tool.name", toolName)
                .setAttribute("gen_ai.tool.type", "function")
                .startSpan();
        try (Scope ignored = call.makeCurrent()) {
            // Destinations can be private addresses or fragments of user input.
            // Export only metadata derived from the argument and structured tool outcome.
            JSONObject arguments = new JSONObject().put("destination", new JSONObject()
                    .put("provided", inputLength > 0).put("length", inputLength));
            call.setAttribute("gen_ai.tool.call.arguments", arguments.toString());

            TravelTool.Execution execution = execute.get();
            JSONObject result = new JSONObject()
                    .put("outcome", execution.outcome().name().toLowerCase(Locale.ROOT))
                    .putOpt("result_count", execution.resultCount());
            if (execution.errorType() != null) {
                result.put("error_type", execution.errorType().getSimpleName());
            }
            call.setAttribute("gen_ai.tool.call.result", result.toString());
            call.setStatus(execution.outcome().failed() ? StatusCode.ERROR : StatusCode.OK);
            return execution;
        } catch (RuntimeException error) {
            // Preserve the original exception for the agent. Its text and stack never enter the span.
            JSONObject failure = new JSONObject().put("outcome", "exception")
                    .put("error_type", error.getClass().getSimpleName());
            call.setAttribute("gen_ai.tool.call.result", failure.toString());
            call.setStatus(StatusCode.ERROR);
            throw error;
        } finally {
            call.end();
        }
    }

    boolean confirmExport() {
        if (provider == null) {
            return false;
        }
        try {
            boolean flushed = provider.forceFlush().join(4, TimeUnit.SECONDS).isSuccess();
            if (flushed && exporter.confirmDelivered()) {
                if (acknowledgments.complete()) {
                    return true;
                }
                System.err.println("The OTLP receiver rejected spans or returned an invalid acknowledgment.");
            }
        } catch (RuntimeException error) {
            // Export exceptions may contain collector details.
        }
        System.err.println("Trace export could not be confirmed for this Input.");
        return false;
    }

    @Override
    public void close() {
        if (provider != null) {
            try {
                provider.close();
            } catch (RuntimeException error) {
                System.err.println("Could not close the Trace exporter cleanly.");
            }
        }
    }

    private static final class CheckedExporter implements SpanExporter {
        private final SpanExporter delegate;
        private final Collection<CompletableResultCode> exports = new ConcurrentLinkedQueue<>();

        CheckedExporter(SpanExporter delegate) {
            this.delegate = delegate;
        }

        @Override
        public CompletableResultCode export(Collection<SpanData> spans) {
            // A per-Input batch avoids concurrent OTLP requests for a burst of tool spans.
            // Record the result before invoking the delegate so an exception counts as a failure.
            CompletableResultCode tracked = new CompletableResultCode();
            exports.add(tracked);
            try {
                CompletableResultCode result = delegate.export(spans);
                result.whenComplete(() -> {
                    if (result.isSuccess()) {
                        tracked.succeed();
                    } else {
                        tracked.fail();
                    }
                });
            } catch (RuntimeException error) {
                tracked.fail();
            }
            return tracked;
        }

        boolean confirmDelivered() {
            return !exports.isEmpty() && CompletableResultCode.ofAll(exports)
                    .join(4, TimeUnit.SECONDS).isSuccess();
        }

        @Override
        public CompletableResultCode flush() {
            return delegate.flush();
        }

        @Override
        public CompletableResultCode shutdown() {
            return delegate.shutdown();
        }
    }
}
