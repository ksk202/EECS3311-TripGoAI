package com.tripgoai;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONParserConfiguration;

/** One TripGoAI session per KUMA Case. */
public final class EvalMain {
    private static final String EVAL_FLAG = "--eval-session";
    private static final JSONParserConfiguration STRICT_JSON =
            new JSONParserConfiguration().withStrictMode();

    private EvalMain() {}

    public static void main(String[] args) {
        if (args.length == 0 || !EVAL_FLAG.equals(args[0])) {
            Main.main(args);
            return;
        }
        if (args.length != 1) {
            System.err.println("Usage: java -jar my-agent.jar --eval-session");
            System.exit(2);
        }

        PrintWriter output = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        // This JVM is dedicated to eval mode. Route application and tool diagnostics
        // away from the original stdout before constructing the agent.
        System.setOut(System.err);
        BufferedReader input = new BufferedReader(new InputStreamReader(
                System.in, StandardCharsets.UTF_8.newDecoder()));
        int status = run(input, output, new OpenAIAdapter(Main.DEFAULT_MODEL, EvalTrace::observeModel));
        if (status != 0) {
            System.exit(status);
        }
    }

    static int run(BufferedReader input, PrintWriter output, OpenAIAdapter adapter) {
        return run(input, output, () -> Main.createController(
                adapter, MemoryManager.inMemory(), TripRepository.inMemory(), null,
                new ToolManager(EvalTrace::observeTool)));
    }

    static int run(BufferedReader input, PrintWriter output, Supplier<TravelAgentController> start) {
        try (input) {
            TravelAgentController controller = start.get();
            TravelAgent.Conversation conversation = new TravelAgent.Conversation();

            String line;
            while ((line = input.readLine()) != null) {
                JSONObject request = new JSONObject(line, STRICT_JSON);
                Object id = request.get("id");
                if (!(id instanceof String) && !(id instanceof Number)) {
                    throw new JSONException("Expected a string or numeric Input id");
                }
                String question = request.getString("input");
                JSONObject settings = request.getJSONObject("otlp");

                String answer;
                boolean exported;
                try (EvalTrace trace = EvalTrace.fromSettings(settings)) {
                    answer = trace.invokeAgent(() -> controller.askAI(question, conversation));
                    exported = trace.confirmExport();
                }
                output.println(new JSONObject().put("id", id).put("output", answer)
                        .put("telemetry_export_ok", exported));
                if (output.checkError()) {
                    throw new IOException("Response pipe closed");
                }
            }
            return 0;
        } catch (JSONException | IOException error) {
            System.err.println("Evaluation protocol failed. Check UTF-8 JSON lines and the response pipe.");
            return 1;
        } catch (RuntimeException error) {
            // Avoid dumping the request, provider response, or exporter settings.
            System.err.println("TripGoAI could not complete the evaluation Input. Check the model and travel services.");
            return 1;
        }
    }
}
