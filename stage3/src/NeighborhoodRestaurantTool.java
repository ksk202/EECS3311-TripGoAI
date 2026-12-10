package com.tripgoai;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class NeighborhoodRestaurantTool implements TravelTool {
    static final String NAME = "nearby_restaurants";
    private static final int RADIUS_METERS = 750;
    private static final int CITY_CENTER_LIMIT_METERS = 8_000;
    private static final double METERS_PER_DEGREE = 111_195;
    private static final Pattern MAP_RESULT = Pattern.compile("\\{[^{}]*\\}");
    private static final Set<String> AREA_TYPES = Set.of(
            "suburb", "neighbourhood", "quarter", "city_district", "borough", "locality");

    @FunctionalInterface
    interface MapSearch {
        String get(String query) throws IOException, InterruptedException;
    }

    @FunctionalInterface
    interface CityGeocode {
        double[] get(String city) throws IOException, InterruptedException;
    }

    private final MapSearch search;
    private final CityGeocode cityGeocode;

    NeighborhoodRestaurantTool() {
        this(RestaurantSearchTool::mapSearch, RestaurantSearchTool::geocode);
    }

    NeighborhoodRestaurantTool(MapSearch search, CityGeocode cityGeocode) {
        this.search = search;
        this.cityGeocode = cityGeocode;
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String execute(String input) {
        return executeWithOutcome(input).text();
    }

    @Override
    public Execution executeWithOutcome(String input) {
        String[] location = input == null ? new String[0] : input.split(",", 2);
        if (location.length != 2 || location[0].isBlank() || location[1].isBlank()) {
            return Execution.of("A neighborhood and city are required.", Outcome.INVALID_INPUT);
        }
        String area = location[0].strip();
        String city = location[1].strip();
        try {
            Coordinates center = findArea(area, city);
            if (center == null) {
                return Execution.namedMatches("The neighborhood location could not be verified.", List.of());
            }
            List<String> names = searchNear(center);
            return Execution.namedMatches(names.isEmpty() ? "No named restaurants were found nearby."
                    : "Named restaurants returned by OpenStreetMap/Nominatim.", names);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Execution.failure("Neighborhood restaurant lookup was interrupted.", Outcome.INTERRUPTED, e);
        } catch (IOException | RuntimeException e) {
            return Execution.failure("Neighborhood restaurant lookup was unavailable.", Outcome.LOOKUP_FAILED, e);
        }
    }

    private Coordinates findArea(String area, String city) throws IOException, InterruptedException {
        String json = search.get("q=" + RestaurantSearchTool.encode(area + ", " + city)
                + countryFilter(city) + "&format=jsonv2&addressdetails=0&limit=5&accept-language=en");
        Matcher areas = MAP_RESULT.matcher(json);
        String cityName = city.split(",", 2)[0].strip();
        List<Coordinates> possibleCenters = new ArrayList<>();
        while (areas.find()) {
            String item = areas.group();
            String name = RestaurantSearchTool.extractString(item, "name");
            String type = RestaurantSearchTool.extractString(item, "type");
            String addressType = RestaurantSearchTool.extractString(item, "addresstype");
            if (!normalized(area).equals(normalized(name))
                    || !(isAreaType(type) || isAreaType(addressType)
                    || "administrative".equals(type))) {
                continue;
            }
            Coordinates coords = Coordinates.read(item);
            if (coords == null) {
                continue;
            }
            String display = RestaurantSearchTool.extractString(item, "display_name");
            if (display != null && Arrays.stream(display.split(","))
                    .skip(1).anyMatch(part -> normalized(part).equals(normalized(cityName)))) {
                return coords;
            }
            possibleCenters.add(coords);
        }
        if (possibleCenters.isEmpty()) {
            return null;
        }

        // The provider may use a localized city name in the address instead of the requested name.
        double[] cityCenter = cityGeocode.get(city);
        Coordinates verifiedCity = new Coordinates(cityCenter[0], cityCenter[1]);
        return possibleCenters.stream()
                .filter(coords -> verifiedCity.distanceTo(coords) <= CITY_CENTER_LIMIT_METERS)
                .min(Comparator.comparingDouble(verifiedCity::distanceTo))
                .orElse(null);
    }

    private List<String> searchNear(Coordinates center) throws IOException, InterruptedException {
        String json = search.get("q=" + RestaurantSearchTool.encode("[restaurant]")
                + "&viewbox=" + RestaurantSearchTool.encode(center.viewbox())
                + "&bounded=1&format=jsonv2&addressdetails=0&limit=20&accept-language=en");
        Matcher venues = MAP_RESULT.matcher(json);
        List<Venue> nearby = new ArrayList<>();
        while (venues.find()) {
            String item = venues.group();
            String category = RestaurantSearchTool.extractString(item, "category");
            if (category == null) {
                category = RestaurantSearchTool.extractString(item, "class");
            }
            if (!"amenity".equals(category)
                    || !"restaurant".equals(RestaurantSearchTool.extractString(item, "type"))) {
                continue;
            }
            String name = RestaurantSearchTool.extractString(item, "name");
            Coordinates location = Coordinates.read(item);
            if (name != null && !name.isBlank() && name.length() <= 120 && !name.matches("(?s).*[\\p{Cntrl}].*")
                    && location != null && center.distanceTo(location) <= RADIUS_METERS) {
                nearby.add(new Venue(name.strip(), center.distanceTo(location)));
            }
        }
        nearby.sort(Comparator.comparingDouble(Venue::distance));
        Map<String, String> names = new LinkedHashMap<>();
        for (Venue venue : nearby) {
            names.putIfAbsent(normalized(venue.name()), venue.name());
        }
        return names.values().stream().limit(8).toList();
    }

    private static boolean isAreaType(String type) {
        return type != null && AREA_TYPES.contains(type);
    }

    private static String countryFilter(String city) {
        int separator = city.lastIndexOf(',');
        String country = separator < 0 ? null : Destination.countryCode(city.substring(separator + 1));
        return country == null ? "" : "&countrycodes=" + country.toLowerCase(Locale.ROOT);
    }

    private static String normalized(String text) {
        return text == null ? "" : Normalizer.normalize(text.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private record Venue(String name, double distance) {}

    private record Coordinates(double latitude, double longitude) {
        static Coordinates read(String item) {
            try {
                double lat = coordinate(item, "lat");
                double lon = coordinate(item, "lon");
                return Math.abs(lat) <= 90 && Math.abs(lon) <= 180 ? new Coordinates(lat, lon) : null;
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        private static double coordinate(String item, String key) {
            String text = RestaurantSearchTool.extractString(item, key);
            if (text != null) {
                return Double.parseDouble(text);
            }
            Double value = RestaurantSearchTool.extractNumber(item, key);
            return value == null ? Double.NaN : value;
        }

        private double longitudeMetersPerDegree() {
            return METERS_PER_DEGREE * Math.cos(Math.toRadians(latitude));
        }

        double distanceTo(Coordinates other) {
            return Math.hypot((other.latitude - latitude) * METERS_PER_DEGREE,
                    (other.longitude - longitude) * longitudeMetersPerDegree());
        }

        String viewbox() {
            double latDelta = RADIUS_METERS / METERS_PER_DEGREE;
            double lonDelta = RADIUS_METERS / longitudeMetersPerDegree();
            return (longitude - lonDelta) + "," + (latitude + latDelta)
                    + "," + (longitude + lonDelta) + "," + (latitude - latDelta);
        }
    }
}
