package com.careerflow.copilotservice.tools.routing;

import java.util.Map;

public interface EmbeddingToolMatcher {

    Map<String, Double> score(String userMessage);
}
