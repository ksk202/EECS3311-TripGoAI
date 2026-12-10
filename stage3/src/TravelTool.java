package com.tripgoai;

import java.util.List;

public interface TravelTool {

    String getName();

    String execute(String input);

    default Execution executeWithOutcome(String input) {
        String text = execute(input);
        Outcome outcome = text == null || text.isBlank() ? Outcome.EMPTY_OUTPUT : Outcome.RETURNED;
        return Execution.of(text, outcome);
    }

    enum Outcome {
        RESULTS(false), NO_RESULTS(false), RETURNED(false), EMPTY_OUTPUT(false),
        INVALID_INPUT(true), NOT_CONFIGURED(true), INTERRUPTED(true), LOOKUP_FAILED(true),
        UPSTREAM_HTTP_ERROR(true), INVALID_UPSTREAM_DATA(true);

        private final boolean failed;

        Outcome(boolean failed) {
            this.failed = failed;
        }

        boolean failed() {
            return failed;
        }
    }

    // Keep the application's text separate from the structured metadata used in traces.
    record Execution(String text, Outcome outcome, Integer resultCount,
                     Class<? extends Exception> errorType, List<String> placeNames) {
        public Execution(String text, Outcome outcome, Integer resultCount,
                         Class<? extends Exception> errorType) {
            this(text, outcome, resultCount, errorType, List.of());
        }

        static Execution namedMatches(String text, List<String> names) {
            return new Execution(text, names.isEmpty() ? Outcome.NO_RESULTS : Outcome.RESULTS,
                    names.size(), null, List.copyOf(names));
        }

        static Execution of(String text, Outcome outcome) {
            return new Execution(text, outcome, null, null);
        }

        static Execution matches(String text, int count) {
            return new Execution(text, count == 0 ? Outcome.NO_RESULTS : Outcome.RESULTS, count, null);
        }

        static Execution failure(String text, Outcome outcome, Exception error) {
            return new Execution(text, outcome, null, error.getClass());
        }
    }
}
