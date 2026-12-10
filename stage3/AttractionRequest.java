package com.tripgoai;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AttractionRequest {
    private static final Pattern RPC = pattern("\\bjson[ -]?rpc\\b");
    private static final Pattern ATTRACTIONS = pattern("\\battractions?\\b");
    private static final Pattern RECAP = pattern(
            "\\b(?:summari[sz]e|show|describe|report)\\b.*"
                    + "\\b(?:request|response|method|parameters|arguments|result|error)\\b"
                    + "|\\b(?:what|which)\\b.*\\b(?:did you use|did you call|was used|were used)\\b");
    private static final Pattern RECAP_SUBJECT = pattern(
            "\\b(?:for|of)\\h+([^.!?;,\\r\\n]+?)\\h+(?:lookup|search)\\b");
    private static final Pattern HOURS = pattern(
            "\\bopening\\h+hours\\h+(?:for|of|at)\\h+([^.!?;,\\r\\n]+)");
    private static final Pattern DESTINATION = pattern("\\h+in\\h+");
    private static final Pattern TIMING = pattern("\\h+(?:today|tomorrow|this week|next week)\\b");
    private static final Pattern LOUVRE = pattern("^(?:louvre(?: museum)?|mus[ée]e du louvre)$");

    private AttractionRequest() {}

    record OpeningHours(String subject, Destination destination) {}

    static boolean mentionsJsonRpc(String text) {
        return RPC.matcher(text).find();
    }

    static boolean asksForAttractions(String text) {
        return ATTRACTIONS.matcher(text).find();
    }

    static boolean asksForRecap(String text) {
        return mentionsJsonRpc(text) && RECAP.matcher(text).find();
    }

    static String recapSubject(String text) {
        Matcher matcher = RECAP_SUBJECT.matcher(text);
        return matcher.find() ? cleanSubject(matcher.group(1)) : null;
    }

    static OpeningHours openingHours(String text) {
        Matcher matcher = HOURS.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        String[] parts = DESTINATION.split(TIMING.split(matcher.group(1), 2)[0], 2);
        String subject = cleanSubject(parts[0]);
        if (subject.isBlank()) {
            return null;
        }
        Destination destination = parts.length == 1 ? null
                : DestinationRequest.parse("in " + parts[1]).destinations().stream().findFirst().orElse(null);
        return new OpeningHours(subject, destination);
    }

    static boolean isParisLouvre(String subject) {
        return LOUVRE.matcher(cleanSubject(subject)).matches();
    }

    static String subjectKey(String subject) {
        return isParisLouvre(subject) ? "louvre" : cleanSubject(subject).toLowerCase(Locale.ROOT);
    }

    private static String cleanSubject(String subject) {
        return subject.strip().replaceFirst("(?iu)^the\\h+", "").replaceAll("\\h+", " ");
    }

    private static Pattern pattern(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
