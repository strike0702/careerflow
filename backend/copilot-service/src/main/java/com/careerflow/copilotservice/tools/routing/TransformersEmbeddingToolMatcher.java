package com.careerflow.copilotservice.tools.routing;

import org.springframework.ai.embedding.EmbeddingModel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class TransformersEmbeddingToolMatcher implements EmbeddingToolMatcher {

    private final EmbeddingModel embeddingModel;
    private final Map<String, float[][]> toolIntentVectors;

    public TransformersEmbeddingToolMatcher(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
        this.toolIntentVectors = buildVectors();
    }

    @Override
    public Map<String, Double> score(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return Map.of();
        }
        float[] query = toArray(embeddingModel.embed(userMessage));
        Map<String, Double> scores = new HashMap<>();
        for (Map.Entry<String, float[][]> entry : toolIntentVectors.entrySet()) {
            double best = 0.0;
            for (float[] intentVector : entry.getValue()) {
                best = Math.max(best, cosineSimilarity(query, intentVector));
            }
            if (best > 0.0) {
                scores.put(entry.getKey(), best);
            }
        }
        return scores;
    }

    private Map<String, float[][]> buildVectors() {
        Map<String, float[][]> vectors = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : ToolIntentCatalog.allIntents().entrySet()) {
            float[][] intentVectors = entry.getValue().stream()
                .map(intent -> toArray(embeddingModel.embed(intent)))
                .toArray(float[][]::new);
            vectors.put(entry.getKey(), intentVectors);
        }
        return Map.copyOf(vectors);
    }

    private float[] toArray(float[] values) {
        return values;
    }

    private double cosineSimilarity(float[] left, float[] right) {
        double dot = 0.0;
        double leftNorm = 0.0;
        double rightNorm = 0.0;
        for (int index = 0; index < left.length; index++) {
            dot += left[index] * right[index];
            leftNorm += left[index] * left[index];
            rightNorm += right[index] * right[index];
        }
        if (leftNorm == 0.0 || rightNorm == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
    }
}
