package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.agent.TextToolCallParser;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.retry.NonTransientAiException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolUseFailedRecoveryTest {

    private ToolUseFailedRecovery recovery;

    @BeforeEach
    void setUp() {
        recovery = new ToolUseFailedRecovery(
            new ObjectMapper(),
            new TextToolCallParser(new ToolRegistry(), new ObjectMapper())
        );
    }

    @Test
    void recoversEqualsJsonSearchApplicationsFromGroqToolUseFailedError() {
        NonTransientAiException ex = new NonTransientAiException("""
            400 - {"error":{"message":"Failed to call a function. Please adjust your prompt. See 'failed_generation' for more details.","type":"invalid_request_error","code":"tool_use_failed","failed_generation":"<function=search_applications={\\"company\\": \\"snapmint\\"}</function>\\n"}}
            """);

        LlmCompletionResult result = recovery.recover(ex).orElseThrow();

        assertEquals(1, result.toolCalls().size());
        assertEquals("search_applications", result.toolCalls().getFirst().name());
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("snapmint"));
    }

    @Test
    void recoversWrappedToolUseFailedError() {
        NonTransientAiException cause = new NonTransientAiException("""
            400 - {"error":{"code":"tool_use_failed","failed_generation":"<function=search_applications={\\"company\\": \\"snapmint\\"}</function>"}}
            """);
        RuntimeException wrapped = new RuntimeException("LLM call failed", cause);

        LlmCompletionResult result = recovery.recover(wrapped).orElseThrow();

        assertEquals("search_applications", result.toolCalls().getFirst().name());
    }

    @Test
    void recoversSearchApplicationsFromGroqToolUseFailedError() {
        NonTransientAiException ex = new NonTransientAiException("""
            400 - {"error":{"message":"Failed to call a function. Please adjust your prompt. See 'failed_generation' for more details.","type":"invalid_request_error","code":"tool_use_failed","failed_generation":"<function=search_applications {\\"company\\": \\"snapmint\\", \\"status\\": \\"APPLIED\\"}</function>"}}
            """);

        LlmCompletionResult result = recovery.recover(ex).orElseThrow();

        assertEquals(1, result.toolCalls().size());
        assertEquals("search_applications", result.toolCalls().getFirst().name());
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("snapmint"));
    }

    @Test
    void ignoresNonToolUseFailedErrors() {
        NonTransientAiException ex = new NonTransientAiException("400 - invalid request");

        assertTrue(recovery.recover(ex).isEmpty());
    }

    @Test
    void recoversJsonToolEnvelopeWithNullOptionalFields() {
        NonTransientAiException ex = new NonTransientAiException("""
            400 - {"error":{"message":"Tool call validation failed","type":"invalid_request_error","code":"tool_use_failed","failed_generation":"{\\"name\\": \\"search_applications\\", \\"arguments\\": {\\"company\\": \\"Groww\\", \\"status\\": null, \\"page\\": 1, \\"size\\": 10}}"}}}
            """);

        LlmCompletionResult result = recovery.recover(ex).orElseThrow();

        assertEquals("search_applications", result.toolCalls().getFirst().name());
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("Groww"));
        assertFalse(result.toolCalls().getFirst().argumentsJson().contains("status"));
    }
}
