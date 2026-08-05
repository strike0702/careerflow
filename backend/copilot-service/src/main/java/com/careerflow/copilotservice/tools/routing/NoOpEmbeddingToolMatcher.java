package com.careerflow.copilotservice.tools.routing;

import java.util.Map;

public final class NoOpEmbeddingToolMatcher implements EmbeddingToolMatcher {

    @Override
    public Map<String, Double> score(String userMessage) {
        return Map.of();
    }
}
