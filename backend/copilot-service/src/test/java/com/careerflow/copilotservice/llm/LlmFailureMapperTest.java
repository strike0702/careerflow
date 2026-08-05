package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.web.client.RestClientResponseException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmFailureMapperTest {

    private LlmFailureMapper mapper;

    @BeforeEach
    void setUp() {
        CopilotProperties properties = new CopilotProperties();
        properties.getLlm().setProvider("groq");
        mapper = new LlmFailureMapper(properties);
    }

    @Test
    void mapsRateLimitFailures() {
        CopilotLlmException mapped = mapper.map(new RuntimeException("HTTP 429 Too Many Requests"));

        assertEquals(CopilotLlmException.Category.PROVIDER_RATE_LIMIT, mapped.category());
        assertTrue(mapped.userMessage().contains("rate limit"));
    }

    @Test
    void mapsHttp429StatusCode() {
        RestClientResponseException ex = new RestClientResponseException(
            "Too Many Requests",
            429,
            "Too Many Requests",
            null,
            null,
            null
        );

        CopilotLlmException mapped = mapper.map(ex);

        assertEquals(CopilotLlmException.Category.PROVIDER_RATE_LIMIT, mapped.category());
    }

    @Test
    void mapsGroqRateLimitMessage() {
        CopilotLlmException mapped = mapper.map(new RuntimeException("Rate limit reached for model llama-3.3-70b-versatile"));

        assertEquals(CopilotLlmException.Category.PROVIDER_RATE_LIMIT, mapped.category());
    }

    @Test
    void mapsToolValidationFailures() {
        CopilotLlmException mapped = mapper.map(new NonTransientAiException(
            "400 - tool call validation failed: parameters for tool update_application_status did not match schema"
        ));

        assertEquals(CopilotLlmException.Category.TOOL_VALIDATION, mapped.category());
    }

    @Test
    void mapsCircuitOpenFailures() {
        CopilotLlmException mapped = mapper.map(CallNotPermittedException.createCallNotPermittedException(
            io.github.resilience4j.circuitbreaker.CircuitBreaker.ofDefaults("llmProvider")
        ));

        assertEquals(CopilotLlmException.Category.CIRCUIT_OPEN, mapped.category());
    }

    @Test
    void apiKeyMessageReferencesConfiguredProvider() {
        CopilotLlmException mapped = mapper.map(new RuntimeException("401 Unauthorized invalid api key"));

        assertTrue(mapped.userMessage().contains("GROQ_API_KEY"));
        assertTrue(mapped.userMessage().contains("COPILOT_LLM_PROVIDER=groq"));
    }
}
