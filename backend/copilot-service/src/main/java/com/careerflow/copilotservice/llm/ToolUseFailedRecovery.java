package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.agent.TextToolCallParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Optional;

/**
 * Recovers tool calls when Groq (and similar providers) reject malformed native tool output
 * but include the raw {@code failed_generation} text in the error payload.
 */
@Component
public class ToolUseFailedRecovery {

    private static final Logger log = LoggerFactory.getLogger(ToolUseFailedRecovery.class);

    private final ObjectMapper objectMapper;
    private final TextToolCallParser textToolCallParser;

    public ToolUseFailedRecovery(ObjectMapper objectMapper, TextToolCallParser textToolCallParser) {
        this.objectMapper = objectMapper;
        this.textToolCallParser = textToolCallParser;
    }

    public Optional<LlmCompletionResult> recover(Throwable ex) {
        NonTransientAiException toolException = findToolUseFailedException(ex);
        if (toolException == null) {
            return Optional.empty();
        }

        String message = toolException.getMessage();
        if (message == null || !message.toLowerCase(Locale.ROOT).contains("tool_use_failed")) {
            return Optional.empty();
        }

        Optional<String> failedGeneration = extractFailedGeneration(message);
        if (failedGeneration.isEmpty()) {
            log.warn("tool_use_failed error had no parseable failed_generation payload");
            return Optional.empty();
        }

        TextToolCallParser.ParseResult parsed = textToolCallParser.parse(failedGeneration.get());
        if (parsed.toolCalls().isEmpty()) {
            log.warn("failed_generation did not yield recoverable tool calls: {}", failedGeneration.get());
            return Optional.empty();
        }

        log.info(
            "Recovered {} tool call(s) from failed_generation: {}",
            parsed.toolCalls().size(),
            parsed.toolCalls().stream().map(LlmToolCall::name).toList()
        );
        return Optional.of(new LlmCompletionResult(parsed.sanitizedContent(), parsed.toolCalls()));
    }

    private static NonTransientAiException findToolUseFailedException(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof NonTransientAiException nonTransientEx) {
                String message = nonTransientEx.getMessage();
                if (message != null && message.toLowerCase(Locale.ROOT).contains("tool_use_failed")) {
                    return nonTransientEx;
                }
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return null;
    }

    private Optional<String> extractFailedGeneration(String message) {
        int jsonStart = message.indexOf('{');
        if (jsonStart < 0) {
            return Optional.empty();
        }

        try {
            JsonNode root = objectMapper.readTree(message.substring(jsonStart));
            JsonNode failedGeneration = root.path("error").path("failed_generation");
            if (failedGeneration.isMissingNode() || failedGeneration.isNull()) {
                return Optional.empty();
            }
            String text = failedGeneration.asText();
            return text.isBlank() ? Optional.empty() : Optional.of(text);
        } catch (Exception ex) {
            log.warn("Failed to parse failed_generation from tool_use_failed error: {}", ex.getMessage());
            return Optional.empty();
        }
    }
}
