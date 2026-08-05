package com.careerflow.copilotservice.tools.routing;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformers.TransformersEmbeddingModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ToolRoutingConfiguration {

    private static final String EMBEDDING_ENABLED = "careerflow.copilot.tools.routing.embedding.enabled";

    @Bean
    @ConditionalOnProperty(name = EMBEDDING_ENABLED, havingValue = "true", matchIfMissing = true)
    EmbeddingModel transformersEmbeddingModel() {
        return new TransformersEmbeddingModel();
    }

    @Bean
    @ConditionalOnProperty(name = EMBEDDING_ENABLED, havingValue = "true", matchIfMissing = true)
    EmbeddingToolMatcher transformersEmbeddingToolMatcher(EmbeddingModel embeddingModel) {
        return new TransformersEmbeddingToolMatcher(embeddingModel);
    }

    @Bean
    @ConditionalOnProperty(name = EMBEDDING_ENABLED, havingValue = "false")
    EmbeddingToolMatcher noOpEmbeddingToolMatcherWhenDisabled() {
        return new NoOpEmbeddingToolMatcher();
    }
}
