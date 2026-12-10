package com.tripgoai;

import com.google.protobuf.InvalidProtocolBufferException;
import io.opentelemetry.common.ComponentLoader;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceResponse;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.common.export.HttpResponse;
import io.opentelemetry.sdk.common.export.HttpSender;
import io.opentelemetry.sdk.common.export.HttpSenderProvider;
import io.opentelemetry.sdk.common.export.MessageWriter;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Adds OTLP acknowledgment checks to the SDK's existing HTTP sender for one Input. */
final class OtlpAcknowledgments implements ComponentLoader {
    private final ComponentLoader defaults =
            ComponentLoader.forClassLoader(OtlpAcknowledgments.class.getClassLoader());
    private final AtomicBoolean complete = new AtomicBoolean(true);

    @Override
    public <T> Iterable<T> load(Class<T> type) {
        if (type != HttpSenderProvider.class) {
            return defaults.load(type);
        }
        return ComponentLoader.loadList(defaults, HttpSenderProvider.class).stream()
                .map(this::observing)
                .map(type::cast)
                .toList();
    }

    boolean complete() {
        return complete.get();
    }

    private HttpSenderProvider observing(HttpSenderProvider provider) {
        return config -> {
            HttpSender sender = provider.createSender(config);
            return new HttpSender() {
                @Override
                public void send(MessageWriter message, Consumer<HttpResponse> onResponse,
                                 Consumer<Throwable> onError) {
                    sender.send(message, response -> {
                        check(response);
                        onResponse.accept(response);
                    }, onError);
                }

                @Override
                public CompletableResultCode shutdown() {
                    return sender.shutdown();
                }
            };
        };
    }

    private void check(HttpResponse response) {
        int status = response.getStatusCode();
        if (status < 200 || status >= 300) {
            return;
        }
        // The SDK treats HTTP 2xx as success. OTLP can acknowledge a request
        // while rejecting spans in the protobuf response body.
        try {
            var reply = ExportTraceServiceResponse.parseFrom(response.getResponseBody());
            if (reply.getPartialSuccess().getRejectedSpans() != 0) {
                complete.set(false);
            }
        } catch (InvalidProtocolBufferException e) {
            complete.set(false);
        }
    }
}
