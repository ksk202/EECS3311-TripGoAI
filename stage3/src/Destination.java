package com.tripgoai;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

record Destination(String city, String countryCode) {
    private static final Map<String, String> COUNTRY_CODES = countryCodes();

    String label() {
        return countryCode == null ? city
                : city + ", " + new Locale("", countryCode).getDisplayCountry(Locale.ENGLISH);
    }

    String cityKey() {
        return city.toLowerCase(Locale.ROOT);
    }

    String key() {
        return cityKey() + "," + (countryCode == null ? "" : countryCode);
    }

    static String countryCode(String countryName) {
        return COUNTRY_CODES.get(countryName.strip().toLowerCase(Locale.ROOT));
    }

    // Open-Meteo expects the place name and country filter as separate parameters.
    static String geocodingQuery(String destination) {
        int separator = destination.lastIndexOf(',');
        String code = separator == -1 ? null : countryCode(destination.substring(separator + 1));
        String name = code == null ? destination : destination.substring(0, separator).strip();
        return "name=" + URLEncoder.encode(name, StandardCharsets.UTF_8)
                + (code == null ? "" : "&countryCode=" + code);
    }

    private static Map<String, String> countryCodes() {
        Map<String, String> codes = new HashMap<>();
        for (String code : Locale.getISOCountries()) {
            String name = new Locale("", code).getDisplayCountry(Locale.ENGLISH);
            codes.put(name.toLowerCase(Locale.ROOT), code);
        }
        codes.put("uk", "GB");
        codes.put("usa", "US");
        codes.put("us", "US");
        codes.put("united states of america", "US");
        codes.put("uae", "AE");
        return Map.copyOf(codes);
    }
}
