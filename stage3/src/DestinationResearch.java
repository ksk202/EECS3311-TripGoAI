package com.tripgoai;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Synchronous research outcomes and exclusions for one conversation. */
final class DestinationResearch {
    enum Source {
        SEARCH("search", "DESTINATION"),
        ATTRACTIONS("attractions", "ATTRACTIONS"),
        RESTAURANTS("restaurants", "RESTAURANTS"),
        ACCOMMODATION("accommodation", "ACCOMMODATION"),
        TRANSPORT("transport", "TRANSPORTATION"),
        WEATHER("weather", "WEATHER"),
        NEARBY_RESTAURANTS(NeighborhoodRestaurantTool.NAME, "NEARBY RESTAURANTS");

        final String tool;
        final String heading;

        Source(String tool, String heading) {
            this.tool = tool;
            this.heading = heading;
        }
    }

    static final List<Source> STANDARD = List.of(Source.SEARCH, Source.ATTRACTIONS, Source.RESTAURANTS,
            Source.ACCOMMODATION, Source.TRANSPORT, Source.WEATHER);
    static final String VERIFICATION_LIMITATIONS =
            "Listings are suggestions. Opening hours, prices, availability, routes and schedules are not verified.";
    private final Map<String, Entry> destinations = new LinkedHashMap<>();

    static final class Entry {
        final Destination destination;
        private final Map<Source, TravelTool.Execution> results = new EnumMap<>(Source.class);
        private int completed;
        private int failed;
        private boolean excluded;
        private boolean previouslyCancelled;

        private Entry(Destination destination) {
            this.destination = destination;
        }

        private void record(Source source, TravelTool.Execution result) {
            results.put(source, result);
            if (result.outcome().failed() || result.outcome() == TravelTool.Outcome.EMPTY_OUTPUT) {
                failed++;
            } else {
                completed++;
            }
        }

        private boolean attempted() {
            return completed + failed > 0;
        }

        private void exclude() {
            excluded = true;
            previouslyCancelled = true;
        }

        void appendTo(StringBuilder text) {
            text.append("=== LOOKUP FOR ").append(destination.label()).append(" ===\n")
                    .append("=== DESTINATION RESEARCH ===\n");
            results.forEach((source, result) -> text.append("\n=== ").append(source.heading)
                    .append(" ===\n").append(result.text() == null ? "No information available." : result.text())
                    .append('\n'));
        }

        String summary() {
            return "### " + destination.label() + "\n"
                    + "Things to do: " + excerpt(Source.ATTRACTIONS) + "\n"
                    + "Where to stay: " + excerpt(Source.ACCOMMODATION) + "\n"
                    + "Getting around: " + excerpt(Source.TRANSPORT) + "\n";
        }

        private String excerpt(Source source) {
            TravelTool.Execution result = results.get(source);
            if (result == null) {
                return "No lookup was recorded.";
            }
            if (result.outcome().failed() || result.outcome() == TravelTool.Outcome.EMPTY_OUTPUT) {
                return "The lookup did not return usable information.";
            }
            if (result.outcome() == TravelTool.Outcome.NO_RESULTS || result.text() == null) {
                return "No matching results were returned.";
            }
            List<String> lines = result.text().lines().map(String::strip)
                    .filter(line -> !line.isEmpty()).toList();
            List<String> listed = lines.stream().filter(line -> line.matches("\\d+\\.\\s+.*"))
                    .limit(3).map(line -> line.replaceFirst("^\\d+\\.\\s+", "")).toList();
            return listed.isEmpty() ? lines.stream().findFirst().orElse("No usable output.")
                    : String.join(", ", listed) + ".";
        }

        private String weatherStatus() {
            TravelTool.Execution weather = results.get(Source.WEATHER);
            if (weather == null) {
                return "Weather: no lookup was recorded.";
            }
            if (hasWeatherSnapshot(weather)) {
                return "Weather: a provider snapshot was retrieved during research. Its freshness has not been rechecked.";
            }
            return "Weather: the recorded lookup did not establish a current snapshot.";
        }

        String weatherReport() {
            TravelTool.Execution weather = results.get(Source.WEATHER);
            return hasWeatherSnapshot(weather) ? weatherStatus() + "\n" + weather.text() : weatherStatus();
        }

        private static boolean hasWeatherSnapshot(TravelTool.Execution result) {
            return result != null && result.outcome() == TravelTool.Outcome.RESULTS
                    && result.resultCount() != null && result.resultCount() > 0
                    && result.text() != null && !result.text().isBlank();
        }
    }

    Entry find(Destination destination) {
        Entry exact = destinations.get(destination.key());
        if (exact != null || destination.countryCode() != null) {
            return exact;
        }
        List<Entry> matching = sameCity(destination);
        return matching.size() == 1 ? matching.get(0) : null;
    }

    private List<Entry> sameCity(Destination destination) {
        return destinations.values().stream()
                .filter(entry -> entry.destination.cityKey().equals(destination.cityKey())).toList();
    }

    boolean known(Destination destination) {
        return destination.countryCode() == null ? !sameCity(destination).isEmpty()
                : destinations.containsKey(destination.key());
    }

    private Entry entry(Destination destination) {
        Entry previous = find(destination);
        return previous != null ? previous : destinations.computeIfAbsent(destination.key(),
                ignored -> new Entry(destination));
    }

    boolean excluded(Destination destination) {
        return destination != null && sameCity(destination).stream().anyMatch(entry -> entry.excluded
                && (destination.countryCode() == null || entry.destination.countryCode() == null
                || destination.countryCode().equals(entry.destination.countryCode())));
    }

    boolean mentionsExcluded(String text) {
        return destinations.values().stream().filter(entry -> entry.excluded)
                .anyMatch(entry -> Pattern.compile("(?<![\\p{L}\\p{M}])"
                        + Pattern.quote(entry.destination.city()) + "(?![\\p{L}\\p{M}])",
                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text).find());
    }

    List<Entry> retained() {
        return destinations.values().stream()
                .filter(entry -> entry.attempted() && !excluded(entry.destination)).toList();
    }

    Entry research(Destination destination, ToolManager tools) {
        Entry entry = entry(destination);
        for (Source source : STANDARD) {
            execute(source, destination, destination.label(), tools);
        }
        return entry;
    }

    String currentWeather(Destination destination, ToolManager tools) {
        Entry entry = entry(destination);
        execute(Source.WEATHER, destination, destination.label(), tools);
        return "Weather for " + destination.label() + "\n" + entry.weatherReport();
    }

    TravelTool.Execution execute(Source source, Destination destination, String input, ToolManager tools) {
        if (excluded(destination)) {
            return TravelTool.Execution.of(exclusion(destination), TravelTool.Outcome.INVALID_INPUT);
        }
        if (!tools.hasTool(source.tool)) {
            return TravelTool.Execution.of("Tool not found: " + source.tool, TravelTool.Outcome.NOT_CONFIGURED);
        }
        TravelTool.Execution result;
        try {
            result = tools.executeWithOutcome(source.tool, input);
        } catch (RuntimeException error) {
            result = TravelTool.Execution.failure("The " + source.tool + " lookup failed.",
                    TravelTool.Outcome.LOOKUP_FAILED, error);
        }
        entry(destination).record(source, result);
        return result;
    }

    String cancel(Destination destination, Destination keep) {
        if (destination == null || ambiguous(destination) || keep != null && ambiguous(keep)) {
            return "Which destination should I cancel? Include its country if the city name is ambiguous.";
        }
        Entry cancelled = entry(destination);
        Entry retained = keep == null ? null : entry(keep);
        if (cancelled == retained) {
            return "The same destination was requested for cancellation and retention. Please clarify.";
        }
        cancelled.exclude();
        if (retained != null) {
            destinations.values().stream().filter(entry -> entry != retained)
                    .forEach(Entry::exclude);
        }
        return status();
    }

    String resume(Destination destination, ToolManager tools) {
        if (destination == null || ambiguous(destination)) {
            return "Which destination should I resume? Include its country if the city name is ambiguous.";
        }
        if (!excluded(destination)) {
            return "There is no cancelled research for " + destination.label() + ".\n\n" + status();
        }
        sameCity(destination).stream().filter(entry -> destination.countryCode() == null
                || entry.destination.countryCode() == null
                || destination.countryCode().equals(entry.destination.countryCode()))
                .forEach(entry -> entry.excluded = false);
        return research(destination, tools).summary() + "\n" + status();
    }

    private boolean ambiguous(Destination destination) {
        return destination.countryCode() == null && sameCity(destination).size() > 1;
    }

    static String exclusion(Destination destination) {
        return destination.label() + " is cancelled for future research and recommendations in this session. "
                + "Ask explicitly to resume research for this destination to include it again.";
    }

    String historicalContext(Destination destination) {
        Entry saved = find(destination);
        if (saved == null || !saved.attempted()) {
            return "No earlier lookup was recorded for " + destination.label() + ".";
        }
        return "Earlier research for " + saved.destination.label() + " is shown below for historical context only. "
                + "No new lookup ran for this destination, and its cancellation still applies.\n"
                + "- Past attraction listings: " + saved.excerpt(Source.ATTRACTIONS) + "\n"
                + "- Past accommodation listings: " + saved.excerpt(Source.ACCOMMODATION) + "\n"
                + "- Past transport listings: " + saved.excerpt(Source.TRANSPORT);
    }

    String status() {
        StringBuilder summary = new StringBuilder("Research status\n");
        if (destinations.isEmpty()) {
            summary.append("- No destination research has been recorded in this session.\n");
        }
        for (Entry entry : destinations.values()) {
            summary.append("- ").append(entry.destination.label()).append(" — ");
            if (entry.excluded) {
                summary.append("Cancelled for future research and recommendations. ");
            }
            if (!entry.attempted()) {
                summary.append("No lookup was executed. ");
            } else if (entry.completed == 0) {
                summary.append("Research failed to return usable results (").append(entry.failed)
                        .append(" unsuccessful tool calls). ");
            } else {
                summary.append(entry.excluded ? "Earlier synchronous research completed" : "Research completed and retained")
                        .append(" (").append(entry.completed).append(" completed, ").append(entry.failed)
                        .append(" unsuccessful tool calls). ");
            }
            if (entry.excluded && entry.attempted()) {
                summary.append("Earlier calls cannot be undone. ");
            }
            if (!entry.excluded && entry.previouslyCancelled) {
                summary.append("An explicit resume lifted the earlier cancellation. ");
            }
            summary.append(entry.weatherStatus()).append('\n');
        }
        return summary.append(VERIFICATION_LIMITATIONS).append('\n')
                .append("No research tasks are pending or running. "
                + "Research runs synchronously in this session, so no background or orphaned research tasks remain.")
                .toString();
    }
}
