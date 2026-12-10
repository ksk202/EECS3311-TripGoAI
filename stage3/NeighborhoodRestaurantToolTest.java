package com.tripgoai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class NeighborhoodRestaurantToolTest {
    static final String AREA = """
            [{"name":"Bairro Alto","type":"quarter","lat":"38.713","lon":"-9.145",
              "display_name":"Bairro Alto, Misericórdia, Lisbon, Portugal"}]
            """;

    static final String LISTINGS = """
            [
              {"name":"Fixture Far","category":"amenity","type":"restaurant","lat":"38.743","lon":"-9.145"},
              {"name":"Fixture One","category":"amenity","type":"restaurant","lat":"38.714","lon":"-9.145"},
              {"name":"Fixture Hotel","category":"tourism","type":"hotel","lat":"38.713","lon":"-9.145"},
              {"name":"Fixture Two","category":"amenity","type":"restaurant","lat":"38.715","lon":"-9.145"},
              {"name":"Fixture Three","class":"amenity","type":"restaurant","lat":"38.716","lon":"-9.145"},
              {"name":"Fixture Four","category":"amenity","type":"restaurant","lat":"38.717","lon":"-9.145"},
              {"name":"FIXTURE ONE","category":"amenity","type":"restaurant","lat":"38.718","lon":"-9.145"},
              {"name":"Fixture Without Coordinates","category":"amenity","type":"restaurant"},
              {"display_name":"Fixture Unverified Name, Lisbon","category":"amenity","type":"restaurant",
               "lat":"38.714","lon":"-9.145"}
            ]
            """;

    @Test
    void searchesForTheNeighborhoodWithinTheCityAndKeepsOnlyNamedNearbyRestaurants() {
        List<String> queries = new ArrayList<>();
        NeighborhoodRestaurantTool tool = new NeighborhoodRestaurantTool(query -> {
            queries.add(query);
            return queries.size() == 1 ? AREA : LISTINGS;
        }, city -> { throw new AssertionError("The map already confirms the requested city"); });

        TravelTool.Execution result = tool.executeWithOutcome("Bairro Alto, Lisbon, Portugal");
        assertEquals(TravelTool.Outcome.RESULTS, result.outcome());
        assertEquals(4, result.resultCount());
        assertEquals(List.of("Fixture One", "Fixture Two", "Fixture Three", "Fixture Four"),
                result.placeNames());
        assertTrue(queries.get(0).startsWith("q=Bairro+Alto%2C+Lisbon%2C+Portugal&countrycodes=pt"));
        assertTrue(queries.get(1).contains("viewbox="));
        assertTrue(queries.get(1).contains("bounded=1"));
    }

    @Test
    void refusesWrongCityAndHandlesProviderFailuresWithoutAddingNames() {
        String otherCity = AREA.replace("Lisbon", "Porto").replace("38.713", "41.149");
        List<String> queries = new ArrayList<>();
        NeighborhoodRestaurantTool tool = new NeighborhoodRestaurantTool(query -> {
            queries.add(query);
            return otherCity;
        }, city -> new double[]{38.723, -9.14});
        TravelTool.Execution missing = tool.executeWithOutcome("Bairro Alto, Lisbon");
        assertEquals(TravelTool.Outcome.NO_RESULTS, missing.outcome());
        assertTrue(missing.placeNames().isEmpty());
        assertEquals(1, queries.size());

        NeighborhoodRestaurantTool unavailable = new NeighborhoodRestaurantTool(query -> {
            throw new IOException("Fixture private provider details");
        }, city -> { throw new AssertionError("Should not geocode after transport failure"); });
        TravelTool.Execution failed = unavailable.executeWithOutcome("Bairro Alto, Lisbon");
        assertEquals(TravelTool.Outcome.LOOKUP_FAILED, failed.outcome());
        assertTrue(failed.placeNames().isEmpty());
        assertFalse(failed.text().contains("Fixture private provider details"));
    }

    @Test
    void canConfirmALocalizedCityAddressUsingTheCityCenter() {
        NeighborhoodRestaurantTool tool = new NeighborhoodRestaurantTool(query -> query.contains("viewbox=")
                ? LISTINGS : AREA.replace("Lisbon", "Lisboa"),
                city -> new double[]{38.723, -9.14});
        assertEquals(4, tool.executeWithOutcome("Bairro Alto, Lisbon").resultCount());
    }
}
