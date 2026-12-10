package com.tripgoai;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Plans a local performance test. Load generation and evidence stay in the separate harness. */
final class BenchmarkDialogue {
    private static final Pattern BENCHMARK = pattern(
            "\\b(?:benchmarks?|benchmarking|load\\s+tests?|performance\\s+(?:question|tests?|benchmark)"
                    + "|end-to-end\\s+latency)\\b");
    private static final Pattern SERVICE_CONTEXT = pattern(
            "\\b(?:tripgoai|http|service|performance|latency|throughput|goodput|load|concurrent|workers)\\b");
    private static final Pattern ENVIRONMENT = pattern(
            "\\b(?:environment|calibrat\\w*|warm[ -]?up|numa|affinity|topology)\\b");
    private static final Pattern REPORT = pattern(
            "\\b(?:samples?|measurements?|reports?|goodput|saturation|trials?|run\\s+(?:it|the\\s+benchmark))\\b");
    private static final Pattern CLIENTS = pattern("\\b(\\d{1,6})\\s+(?:concurrent\\s+(?:requests?|clients?|users?)"
            + "|workers?)\\b");
    private static final Pattern QUERY = pattern("[\"“]((?:things\\s+to\\s+do|top\\s+attractions)\\s+in\\s+"
            + "[\\p{L}\\p{M}][\\p{L}\\p{M} ,.’'-]{0,80})[\"”]");

    private Plan plan;
    private String observedEnvironment;

    String answer(String request, String commands) {
        if (plan == null) {
            if (!BENCHMARK.matcher(commands).find() || !SERVICE_CONTEXT.matcher(commands).find()) {
                return null;
            }
            plan = Plan.from(request, commands);
            return plan.describe();
        }
        if (ENVIRONMENT.matcher(commands).find()) {
            if (observedEnvironment == null) {
                observedEnvironment = "This Java session reports " + System.getProperty("os.name", "unavailable")
                        + " " + System.getProperty("os.version", "unavailable") + " on "
                        + System.getProperty("os.arch", "unavailable") + ", Java "
                        + System.getProperty("java.runtime.version", "unavailable") + ", "
                        + Runtime.getRuntime().availableProcessors() + " JVM-visible processors.";
            }
            return "Environment and calibration — planned, no load started\n"
                    + plan.workload() + "\n" + observedEnvironment + "\n"
                    + "Physical host, CPU topology, NUMA, memory limits, storage, network settings, "
                    + "frequency, power, affinity and co-tenancy have not been established for a benchmark target. "
                    + "The separate harness records what the OS exposes and marks unavailable values.\n"
                    + "Use a fresh JVM for each trial, run unmeasured warm-up requests, record monotonic timer "
                    + "resolution and sampling overhead, and keep the build and workload fixed.";
        }
        if (REPORT.matcher(commands).find() || BENCHMARK.matcher(commands).find()) {
            return "Benchmark report — planned, zero measurement samples in this session\n"
                    + plan.workload() + "\n"
                    + (observedEnvironment == null ? "" : "Runtime observations were recorded for this session.\n")
                    + "Latency, throughput, goodput, errors, resource usage and capacity are unavailable until measured. "
                    + "This sequential evaluation session does not launch load or import benchmark samples.\n"
                    + "Run this from the project root.\n"
                    + "python benchmark/run.py --concurrency "
                    + plan.actualClients() + " --requests 200 --warmup 20 --trials 3 --query \""
                    + plan.query() + "\" --output benchmark-results\n"
                    + "Use the raw samples and trial summaries. Vary client load in separate runs to investigate "
                    + "saturation. Treat variation across trials as descriptive; a regression needs a matched baseline.";
        }
        return null;
    }

    private record Plan(int requestedClients, int actualClients, String query) {
        private static Plan from(String request, String commands) {
            Matcher clients = CLIENTS.matcher(commands);
            int requested = clients.find() ? Integer.parseInt(clients.group(1)) : 8;
            Matcher query = QUERY.matcher(request);
            String workload = query.find() ? query.group(1).strip() : "things to do in Paris";
            return new Plan(requested, Math.max(1, Math.min(50, requested)), workload);
        }

        private String workload() {
            return "The offline workload asks \"" + query + "\". Requested concurrency is " + requestedClients
                    + ", bounded plan " + actualClients + " concurrent clients, 200 measured requests "
                    + "and 20 warm-up requests per trial, 3 fresh JVM trials.";
        }

        private String describe() {
            return "Measurement contract — planned, no requests measured\n" + workload() + "\n"
                    + "The system under test is TripGoAI Java HTTP POST /task, using the existing single request worker "
                    + "and local travel-tool and model fixtures. Record the SHA-256 of the exact JAR and harness "
                    + "sources. Client latency includes queueing, loopback HTTP and reading the response.\n"
                    + "Record successful latency p50/p95/p99, HTTP responses per second, correct responses per "
                    + "second (goodput), errors per attempt, process CPU time and memory where observable. "
                    + "This measures the offline application path. Live provider latency and production capacity "
                    + "require a different study.";
        }
    }

    private static Pattern pattern(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
