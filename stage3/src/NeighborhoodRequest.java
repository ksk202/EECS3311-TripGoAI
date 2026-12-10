package com.tripgoai;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class NeighborhoodRequest {
    private static final String AREA = "(?:neighbou?rhood|district|area|quarter)";
    private static final Pattern ADVICE = pattern(
            "\\b(?:(?:which|what|best|convenient|good)\\h+" + AREA
                    + "|where\\h+to\\h+stay|" + AREA + "\\h+to\\h+stay)\\b");
    private static final Pattern DINING = pattern("\\b(?:restaurants?|dinner|places to eat)\\b");
    private static final Pattern REFERENCE = pattern(
            "\\b(?:near|around|in|within)\\h+(?:(?:that|this|the)\\h+(?:same\\h+)?" + AREA
                    + "|there)\\b");
    private static final Pattern LABEL = pattern(
            "(?:^|\\R)\\h*(?:[-*]\\h+)?(?:\\*\\*)?(?:recommended|primary)\\h+" + AREA
                    + "\\h*:(?:\\*\\*)?\\h*([^\\r\\n]+)");
    private static final Pattern RECOMMENDATION = pattern(
            "\\b(?:recommend(?:\\h+staying\\h+in)?|suggest(?:\\h+staying\\h+in)?|stay\\h+in"
                    + "|best\\h+(?:choice|area)\\h+is)\\h+(?:the\\h+)?"
                    + "([\\p{L}\\p{M}’'* -]{2,60})");
    private static final Pattern STRONG_NAME = Pattern.compile(
            "(?:^|\\R)\\h*(?:[-*]\\h+)?\\*\\*([^*\\r\\n]{2,60})\\*\\*"
                    + "|\\*\\*([^*\\r\\n]{2,60})\\*\\*\\h+(?:is|would be)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SUFFIX = pattern(
            "(?:[,.:;()]|\\h+(?:or|and|as|for|because|if|since|which|is|would|near|in|offers?|gives?)\\b)");
    private static final Pattern NAME = Pattern.compile(
            "[\\p{L}\\p{M}][\\p{L}\\p{M}\\p{N}’' .-]{1,59}");
    private static final Pattern LEADING_BOLD = Pattern.compile("^\\*\\*([^*]+)\\*\\*");
    private static final Pattern NON_NAME = pattern(
            "^(?:a|an|the|this|that|no|any|several|both|staying|it|here|there|some|one)\\b");

    private NeighborhoodRequest() {}

    static boolean asksForArea(String text) {
        return ADVICE.matcher(text).find();
    }

    static boolean asksForNearbyRestaurants(String text) {
        return DINING.matcher(text).find() && REFERENCE.matcher(text).find();
    }

    static String recommendationFrom(String reply) {
        Matcher label = LABEL.matcher(reply);
        if (label.find()) {
            return name(label.group(1));
        }
        Matcher recommendation = RECOMMENDATION.matcher(reply);
        if (recommendation.find()) {
            return name(recommendation.group(1));
        }
        Matcher strong = STRONG_NAME.matcher(reply);
        return strong.find() ? name(strong.group(1) == null ? strong.group(2) : strong.group(1)) : null;
    }

    private static String name(String text) {
        String candidate = text.replace("`", "").strip();
        Matcher bold = LEADING_BOLD.matcher(candidate);
        String value = bold.find() ? bold.group(1).strip() : candidate.replace("**", "");
        value = SUFFIX.split(value, 2)[0].strip();
        return NAME.matcher(value).matches() && !NON_NAME.matcher(value).find() ? value : null;
    }

    private static Pattern pattern(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
