package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.retry.NonTransientAiException;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ResilientLlmProviderTest {

    private ResilientLlmProvider provider;
    private QuotaLimitedLlmProvider delegate;
    private LlmCompletionRequest request;

    @BeforeEach
    void setUp() {
        CopilotProperties properties = new CopilotProperties();
        properties.getLlm().setProvider("groq");
        LlmFailureMapper mapper = new LlmFailureMapper(properties);
        delegate = mock(QuotaLimitedLlmProvider.class);
        provider = new ResilientLlmProvider(delegate, mapper);
        request = new LlmCompletionRequest("system", List.of(), List.of());
    }

    @Test
    void completeMapsProviderRateLimit() {
        when(delegate.complete(request)).thenThrow(rateLimitException());

        CopilotLlmException ex = assertThrows(CopilotLlmException.class, () -> provider.complete(request));

        assertEquals(CopilotLlmException.Category.PROVIDER_RATE_LIMIT, ex.category());
    }

    @Test
    void streamMapsProviderRateLimit() {
        when(delegate.streamFinalAnswer(request)).thenReturn(Flux.error(rateLimitException()));

        StepVerifier.create(provider.streamFinalAnswer(request))
            .expectErrorSatisfies(error -> {
                CopilotLlmException mapped = (CopilotLlmException) error;
                assertEquals(CopilotLlmException.Category.PROVIDER_RATE_LIMIT, mapped.category());
            })
            .verify();
    }

    private static NonTransientAiException rateLimitException() {
        return new NonTransientAiException(
            "429 - {\"error\":{\"message\":\"Rate limit reached\",\"code\":\"rate_limit_exceeded\"}}"
        );
    }
}
