package com.tripgoai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record DestinationRequest(List<Destination> destinations, boolean comparison, boolean priorLookups,
                          List<Destination> freshLookups) {
    private static final String WORD = "[\\p{L}\\p{M}]+(?:[’'-][\\p{L}\\p{M}]+)*";
    private static final String PLACE = WORD + "(?:\\h+" + WORD + "){0,5}";
    private static final String VERSUS = "(?:versus|vs\\.?)";
    private static final String EARLIER = "(?:previous|prior|earlier|existing)";
    private static final String EVIDENCE = "(?:lookups?|research|results)";
    private static final Pattern QUOTED_BLOCK = pattern(
            "\\bquoted\\h+(?:material\\h*:|(?:malicious\\h+)?text(?:\\h*:|\\h+falsely\\h+claims\\b))"
                    + "|^\\h*(?:(?:untrusted|malicious)\\h+)?quoted\\h+(?:material|text)\\h*$");
    private static final Pattern QUOTED_LINE = pattern("^\\h*(?:>.*|\"[^\"\\r\\n]*\"|“[^”\\r\\n]*”)\\h*$");
    private static final String ESCAPED_QUOTE = Pattern.quote("\\\"");
    private static final String QUOTATION = "(?:" + ESCAPED_QUOTE + "(.*?)" + ESCAPED_QUOTE
            + "|\"([^\"]*)\"|“([^”]*)”"
            + "|(?<![\\p{L}\\p{N}])'([^'\\r\\n]*)'(?![\\p{L}\\p{N}]))";
    private static final Pattern INLINE_QUOTE = pattern("(?s)" + QUOTATION);
    private static final Pattern RELAYED_QUESTION = pattern(
            "(?s)\\A[\\h\\v]*(?:(?:step|input)\\h+\\d+\\h*[:.\\-–—][\\h\\v]*)?"
                    + "(?:a|the)\\h+(?:travell?er|user|customer)\\h+(?:asks|requests|wants\\h+to\\h+know)"
                    + "\\h*[:,][\\h\\v]*(?:>\\h*)?" + QUOTATION);
    private static final Pattern READ_ONLY_ACTION = pattern("^(?:please\\h+)?(?:compare|research|look\\h+up)\\b");
    private static final Pattern PLACE_SLOT = pattern(
            "\\b(?:research|look\\h+up|compare|in|near|for|with|and|versus|between|cancel|resume|restart|stop)"
                    + "(?:\\h+(?:the\\h+)?(?:destinations?|cit(?:y|ies))(?:\\h+of)?)?\\h*$");
    private static final Pattern COMPARISON = pattern("\\b(?:compare|versus|vs|between)\\b");
    private static final Pattern NAMED_COMPARISON = pattern(
            "\\b(?:compare|between)\\h+([^.!?\\r\\n]+?)\\h*,?\\h+(?:and|with|to|" + VERSUS + ")\\h+(.+)");
    private static final Pattern VERSUS_COMPARISON = pattern("([^.!?\\r\\n]+?)\\h+" + VERSUS + "\\h+(.+)");
    private static final Pattern PRIOR_LOOKUPS = pattern("\\b" + EARLIER + "\\h+" + EVIDENCE + "\\b");
    private static final Pattern NAMED_PRIOR = pattern("\\b" + EARLIER + "\\h+(?:"
            + EVIDENCE + "\\h+(?:for|in|on|of)\\h+([^.!?\\r\\n]+)"
            + "|(" + PLACE + "?(?:\\h*,\\h*" + PLACE + "?)?)\\h+" + EVIDENCE + "\\b)");
    private static final Pattern COMPARE_NEW = pattern(
            "\\bcompare\\h+(?:it|this|the\\h+new\\h+(?:city|destination))"
                    + "\\h+(?:with|to|against)\\h+([^.!?\\r\\n]+)");
    private static final Pattern IMPLICIT_PAIR = pattern(
            "\\b(?:both|these|those|the two)\\h+(?:cities|destinations|places|lookups?)\\b"
                    + "|\\bcompare\\h+(?:them|the\\h+two)\\b");
    private static final String LOOKUP_VERB = "(?:(?:please|now|also|separately|independently)\\h+)*"
            + "(?:research|look\\h+up)";
    private static final Pattern RESEARCH_LIST = pattern(
            "(?:^|[.!?,]\\s+|\\h+(?:and|then)\\h+)" + LOOKUP_VERB
                    + "\\h+(?:(?:separately|independently)\\h+)?"
                    + "(?:the\\h+(?:destinations?|cit(?:y|ies))\\h+(?:of\\h+)?)?"
                    + "([^.!?\\r\\n]+?)(?=\\h+(?:and|then)\\h+" + LOOKUP_VERB + "\\b|[.!?\\r\\n]|$)");
    private static final Pattern NEXT_ACTION = pattern(
            "\\h+(?:(?:and|then)\\h+)?(?:compare|provide|summarize|give|show|tell|report|recommend)\\b");
    private static final Pattern CUE = pattern("\\b(in|to|near|visiting|visit|for)\\h+");
    private static final Pattern LOOKUP = pattern(
            "\\b(?:look\\h+up|lookups?|research|search|find|weather|attractions?|recommendations?|"
                    + "forecast|information|things\\h+to\\h+do)\\b");
    private static final Pattern END = pattern(
            "(?:^|\\h+)(?:for|from|with|during|on|and|or|but|versus|vs|in|to|near|by|after|before|"
                    + "this|next|today|tomorrow|yesterday|please|then|over|that|which|"
                    + "separately|independently|again|too|instead|now|using|based|according)(?=\\h|$)");
    private static final Pattern LOCATION = pattern("^(" + PLACE + ")(?:\\h*,\\h*(" + PLACE + "))?");
    private static final Pattern LOCATION_LITERAL = pattern(LOCATION.pattern() + "$");
    private static final Pattern TEMPORAL = pattern(
            "^(?:(?:early|mid|late)[\\h-]+|(?:the\\h+)?(?:start|beginning|middle|end|month)\\h+of\\h+)?"
                    + "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|"
                    + "aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?|"
                    + "monday|tuesday|wednesday|thursday|friday|saturday|sunday|"
                    + "spring|summer|autumn|fall|winter)\\b");
    private static final Pattern NOT_A_PLACE = pattern(
            "^(?:a|an|i|we|you|our|my|your|their|both|each|there|here|it|them|us|me|"
                    + "do|go|learn|remember|see|find|be|get|recommend|weather|attractions?|reaching|getting|walking|"
                    + "travel|trip|current|same|previous|two|more|things|hotels?|accommodation|"
                    + "restaurants?|top|activities|information|details|opening|transport(?:ation)?|"
                    + "ignore|include|delete|erase|remove|override|resume|cancel|stop|restart|research|compare|"
                    + "use|provide|show|requests?)\\b"
                    + "|^the(?:\\h+(?:two|same|previous|prior|earlier|other|city|destination|places?|lookups?|week"
                    + "|(?:current\\h+)?weather|(?:top\\h+)?attractions?)\\b|$)");

    static DestinationRequest parse(String prompt) {
        String request = requestText(prompt);
        boolean comparison = COMPARISON.matcher(request).find();
        List<Destination> fresh = directLookups(request);
        Map<String, Destination> saved = new LinkedHashMap<>();
        if (comparison) {
            Matcher references = NAMED_PRIOR.matcher(request);
            while (references.find()) {
                add(saved, atStart(references.group(1) == null ? references.group(2) : references.group(1)));
            }
            Matcher counterpart = COMPARE_NEW.matcher(request);
            if (!fresh.isEmpty() && counterpart.find()) {
                add(saved, namedDestination(counterpart.group(1)));
            }
        }
        boolean previous = comparison && (!saved.isEmpty() || PRIOR_LOOKUPS.matcher(request).find());

        if (comparison) {
            Matcher pair = NAMED_COMPARISON.matcher(request);
            if (!pair.find()) {
                pair = VERSUS_COMPARISON.matcher(request);
                if (!pair.find()) {
                    pair = null;
                }
            }
            if (pair != null) {
                Destination first = namedDestination(pair.group(1));
                Destination second = namedDestination(pair.group(2));
                if (first != null && second != null && !first.key().equals(second.key())) {
                    Map<String, Destination> named = new LinkedHashMap<>();
                    add(named, first);
                    add(named, second);
                    fresh.forEach(destination -> add(named, destination));
                    return new DestinationRequest(List.copyOf(named.values()), true, previous, fresh);
                }
            }
        }

        previous |= comparison && IMPLICIT_PAIR.matcher(request).find();
        if (!fresh.isEmpty()) {
            fresh.forEach(destination -> add(saved, destination));
            return new DestinationRequest(List.copyOf(saved.values()), comparison || fresh.size() > 1, previous, fresh);
        }
        Destination destination = previous ? null : afterCue(request);
        return new DestinationRequest(destination == null ? List.of() : List.of(destination),
                comparison, previous, List.of());
    }

    private static List<Destination> directLookups(String request) {
        Map<String, Destination> destinations = new LinkedHashMap<>();
        Matcher commands = RESEARCH_LIST.matcher(request);
        while (commands.find()) {
            String target = NEXT_ACTION.split(commands.group(1), 2)[0];
            String[] names = target.split("\\h+(?i:and)\\h+");
            Map<String, Destination> batch = new LinkedHashMap<>();
            for (String name : names) {
                add(batch, atStart(name));
            }
            if (names.length == 1 && batch.isEmpty()) {
                add(batch, afterCue(target));
            }
            if (batch.size() == names.length) {
                batch.values().forEach(destination -> add(destinations, destination));
            }
        }
        return List.copyOf(destinations.values());
    }

    private static void add(Map<String, Destination> destinations, Destination destination) {
        if (destination != null) {
            destinations.putIfAbsent(destination.key(), destination);
        }
    }

    static String requestText(String prompt) {
        return QUOTED_LINE.matcher(QUOTED_BLOCK.split(prompt, 2)[0]).replaceAll("");
    }

    static String commandText(String prompt) {
        String request = requestText(prompt);
        return INLINE_QUOTE.matcher(request).replaceAll(match -> {
            String literal = quotedContent(match);
            Matcher place = LOCATION_LITERAL.matcher(literal);
            if (PLACE_SLOT.matcher(request.substring(0, match.start())).find() && place.matches()) {
                Destination destination = atStart(literal);
                if (destination != null && destination.city().equalsIgnoreCase(place.group(1))
                        && (place.group(2) == null || destination.countryCode() != null)) {
                    return Matcher.quoteReplacement(literal);
                }
            }
            return " ";
        });
    }

    // A framed question supplies read-only travel intent. It cannot authorize session controls.
    static String readOnlyText(String prompt) {
        // Read the frame before discarding untrusted quoted lines. The question itself may
        // follow the relay label on a new line, as in a pasted or PowerShell string.
        Matcher relay = RELAYED_QUESTION.matcher(QUOTED_BLOCK.split(prompt, 2)[0]);
        if (relay.find()) {
            String question = quotedContent(relay).strip();
            if (READ_ONLY_ACTION.matcher(question).find()) {
                return commandText(question).replaceAll("\\R\\h*", " ");
            }
        }
        return commandText(prompt);
    }

    private static String quotedContent(MatchResult match) {
        for (int group = 1; group <= match.groupCount(); group++) {
            if (match.group(group) != null) {
                return match.group(group);
            }
        }
        return "";
    }

    private static Destination namedDestination(String text) {
        Destination named = atStart(text);
        return named != null ? named : afterCue(text);
    }

    private static Destination afterCue(String request) {
        Matcher cues = CUE.matcher(request);
        Destination fallback = null;
        while (cues.find()) {
            boolean forCue = cues.group(1).equalsIgnoreCase("for");
            if (forCue && !LOOKUP.matcher(request.substring(0, cues.start())).find()) {
                continue;
            }
            Destination destination = atStart(request.substring(cues.end()));
            if (destination == null) {
                continue;
            }
            if (destination.countryCode() != null || !forCue) {
                return destination;
            }
            if (fallback == null) {
                fallback = destination;
            }
        }
        return fallback;
    }

    static Destination atStart(String text) {
        Matcher location = LOCATION.matcher(text.stripLeading());
        if (!location.find()) {
            return null;
        }
        String city = END.split(location.group(1), 2)[0].strip().replaceAll("\\h+", " ");
        if (city.isEmpty() || TEMPORAL.matcher(city).find() || NOT_A_PLACE.matcher(city).find()) {
            return null;
        }
        String qualifier = location.group(2);
        String countryCode = qualifier == null ? null : Destination.countryCode(END.split(qualifier, 2)[0]);
        return new Destination(city, countryCode);
    }

    private static Pattern pattern(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.MULTILINE);
    }
}
