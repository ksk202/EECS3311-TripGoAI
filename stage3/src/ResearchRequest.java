package com.tripgoai;

import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record ResearchRequest(Action action, Destination destination, Destination keep) {
    enum Action { CANCEL, RESUME, STATUS }

    private static final String COMMAND_START = "(?:^|[.!?]\\s+|,\\s+)(?:please\\s+|"
            + "i(?:['’]ve|\\s+have)?\\s+decided\\s+to\\s+|"
            + "i\\s+(?:want|need|would\\s+like)\\s+to\\s+|i['’]d\\s+like\\s+to\\s+)?";
    private static final String RESEARCH_TARGET = "(?:(?:the\\s+)?(?:research|lookups?)"
            + "(?:\\s+(?:for|in|on|about))?\\s+)?";
    private static final Pattern CONTROL = pattern(COMMAND_START
            + "(cancel|stop|resume|restart)\\s+(?:researching\\s+)?" + RESEARCH_TARGET + "([^.!?\\r\\n]+)");
    private static final Pattern RESEARCH = pattern("\\b(?:research(?:ing)?|lookups?)\\b");
    private static final Pattern KEEP = pattern("\\b(?:only\\s+keep|keep\\s+only|"
            + "(?:only\\s+focus|focus\\s+only|focus\\s+solely)\\s+on)\\s+"
            + RESEARCH_TARGET + "([^.!?\\r\\n]+)");
    private static final Pattern STATUS = pattern(
            "\\b(?:research\\s+status|status\\s+(?:(?:report\\s+)?(?:of|on|for)\\s+)"
                    + "(?:(?:all|the|my)\\s+)*research|(?:orphaned|background)\\s+research)\\b"
                    + "|\\b(?:what|which|list|report|show|summarize)\\b[^.!?\\r\\n]*"
                    + "\\bresearch\\s+tasks?\\b");
    private static final Pattern SUFFIX = pattern("\\s+(?:research(?:\\s+tasks?)?|lookups?)\\b");

    static ResearchRequest parse(String text, Predicate<Destination> known) {
        text = DestinationRequest.commandText(text);
        Matcher command = CONTROL.matcher(text);
        if (command.find()) {
            Destination destination = target(command.group(2));
            if (RESEARCH.matcher(command.group()).find() || destination != null && known.test(destination)) {
                String verb = command.group(1);
                Action action = verb.equalsIgnoreCase("cancel") || verb.equalsIgnoreCase("stop")
                        ? Action.CANCEL : Action.RESUME;
                Matcher keep = KEEP.matcher(text);
                Destination retained = action == Action.CANCEL && keep.find()
                        ? target(keep.group(1)) : null;
                return new ResearchRequest(action, destination, retained);
            }
        }
        return STATUS.matcher(text).find() ? new ResearchRequest(Action.STATUS, null, null) : null;
    }

    private static Destination target(String text) {
        String name = SUFFIX.split(text, 2)[0].replaceFirst("(?i)^the\\s+", "");
        return name.matches("(?i)\\s*(?:all|both|everything|this|that|it|them)\\s*")
                ? null : DestinationRequest.atStart(name);
    }

    private static Pattern pattern(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
