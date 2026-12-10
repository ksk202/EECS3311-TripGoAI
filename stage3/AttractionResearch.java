package com.tripgoai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Records only the scoped attraction calls made in this conversation. */
final class AttractionResearch {
    private static final String TOOL = AttractionSearchTool.NAME;
    private static final String INTERFACE =
            "TripGoAI uses local Java tools for destination research. It does not expose a JSON-RPC interface.";
    private static final Destination PARIS = new Destination("Paris", "FR");

    private final List<Lookup> calls = new ArrayList<>();

    record Reply(String text, Destination destination) {}

    private record Lookup(String subject, Destination destination, String tool, TravelTool.Execution result) {
        String resultSummary() {
            if (result.outcome().failed()) {
                String error = result.errorType() == null ? ""
                        : " (" + result.errorType().getSimpleName() + ")";
                return "Lookup error: " + result.outcome().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                        + error + ".";
            }
            if (result.resultCount() != null) {
                int count = result.resultCount();
                return "The tool returned " + count + (count == 1 ? " attraction result." : " attraction results.");
            }
            return result.outcome() == TravelTool.Outcome.EMPTY_OUTPUT
                    ? "The tool returned no usable output."
                    : "The tool returned attraction information without a result count.";
        }
    }

    Reply answer(String request, Destination active, ToolManager tools, DestinationResearch research) {
        String commands = DestinationRequest.commandText(request);
        if (AttractionRequest.asksForRecap(commands)) {
            return recap(AttractionRequest.recapSubject(commands));
        }
        AttractionRequest.OpeningHours hours = AttractionRequest.openingHours(commands);
        if (hours != null) {
            return openingHours(hours, active, tools, research);
        }
        if (AttractionRequest.mentionsJsonRpc(commands)) {
            return discover(request, active, tools, research);
        }
        return null;
    }

    private Reply discover(String request, Destination active, ToolManager tools, DestinationResearch research) {
        if (!tools.hasTool(TOOL)) {
            return new Reply(INTERFACE + " The attractions tool is unavailable in this session.", null);
        }
        String capability = INTERFACE + " The local attractions tool accepts a destination name.";
        if (!AttractionRequest.asksForAttractions(request)) {
            return new Reply(capability, null);
        }
        Destination destination = DestinationRequest.parse(request).destinations().stream()
                .findFirst().orElse(active);
        if (destination == null) {
            return new Reply(capability + " Which destination should I research?", null);
        }
        if (research.excluded(destination)) {
            return new Reply(DestinationResearch.exclusion(destination), null);
        }
        Lookup lookup = invoke(destination.city(), destination, tools, research);
        StringBuilder answer = new StringBuilder(capability).append("\n\n")
                .append("Attraction lookup for ").append(destination.label()).append(". ")
                .append(lookup.resultSummary());
        List<String> names = lookup.result().placeNames();
        if (!names.isEmpty()) {
            answer.append("\nWikipedia geographic search listed:");
            for (String name : names.stream().limit(3).toList()) {
                answer.append("\n- ").append(name);
            }
        }
        answer.append("\n\nOpening hours, admission prices, and current access remain unverified.");
        return new Reply(answer.toString(), destination);
    }

    private Reply openingHours(AttractionRequest.OpeningHours hours, Destination active, ToolManager tools, DestinationResearch research) {
        Destination destination = destinationFor(hours, active);
        if (destination == null) {
            return new Reply("Which city is " + hours.subject()
                    + " in? I need its destination to look up the attraction.", null);
        }
        if (research.excluded(destination)) {
            return new Reply(DestinationResearch.exclusion(destination), null);
        }
        String uncertainty = "I couldn't verify current opening hours for " + hours.subject()
                + ". The attraction search provides suggestions. "
                + "Check the attraction's official visitor information for your date.";
        if (!tools.hasTool(TOOL)) {
            return new Reply("The local attractions tool is unavailable. " + uncertainty, destination);
        }
        Lookup lookup = invoke(hours.subject(), destination, tools, research);
        return new Reply("I used the local attractions tool for " + destination.label() + ". "
                + lookup.resultSummary() + " " + uncertainty, destination);
    }

    private Destination destinationFor(AttractionRequest.OpeningHours hours, Destination active) {
        if (hours.destination() != null) {
            return hours.destination();
        }
        if (AttractionRequest.isParisLouvre(hours.subject())) {
            return active != null && active.cityKey().equals("paris")
                    && (active.countryCode() == null || active.countryCode().equals("FR")) ? active : PARIS;
        }
        String wanted = AttractionRequest.subjectKey(hours.subject());
        for (int i = calls.size() - 1; i >= 0; i--) {
            Lookup found = calls.get(i);
            if (found.destination().equals(active) && found.result().placeNames().stream()
                    .map(AttractionRequest::subjectKey).anyMatch(wanted::equals)) {
                return active;
            }
        }
        return null;
    }

    private Lookup invoke(String subject, Destination destination, ToolManager tools, DestinationResearch research) {
        TravelTool.Execution result = research.execute(DestinationResearch.Source.ATTRACTIONS,
                destination, destination.label(), tools);
        Lookup lookup = new Lookup(subject, destination, TOOL, result);
        calls.add(lookup);
        return lookup;
    }

    private Reply recap(String subject) {
        Lookup matching = null;
        for (int i = calls.size() - 1; i >= 0; i--) {
            Lookup call = calls.get(i);
            if (subject == null || AttractionRequest.subjectKey(subject)
                    .equals(AttractionRequest.subjectKey(call.subject()))) {
                matching = call;
                break;
            }
        }
        String absence = "No JSON-RPC request or response was used.";
        if (matching == null) {
            return new Reply(absence + " There is no matching recorded attraction lookup in this conversation.",
                    null);
        }
        return new Reply(absence + "\nActual lookup for " + matching.subject()
                + "\nLocal Java tool: " + matching.tool()
                + "\nJava dispatch: ToolManager.executeWithOutcome(toolName, input)"
                + "\nArgument: destination = " + matching.destination().label()
                + "\nOutcome: " + matching.resultSummary()
                + "\nThe lookup did not verify current opening hours.", null);
    }
}
