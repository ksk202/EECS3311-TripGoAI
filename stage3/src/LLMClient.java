package com.tripgoai;

import java.util.List;

public interface LLMClient {

    record Turn(String user, String assistant) {}

    String generate(String prompt);

    default String generate(String prompt, List<Turn> history) {
        if (!history.isEmpty()) {
            throw new UnsupportedOperationException("Model client does not support chat history.");
        }
        return generate(prompt);
    }

    TripRequest extractTripRequest(String text);
}

