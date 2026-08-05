package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.shared.guardrails.GuardrailStoreUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Locale;

@Component
public class  LlmFailureMapper {

    private static final Logger log = LoggerFactory.getLogger(LlmFailureMapper.class);

    private final String configuredProvider;

    public LlmFailureMapper(CopilotProperties properties) {
        this.configuredProvider = properties.getLlm().getProvider();
    }

    public CopilotLlmException map(Throwable ex) {
        if (ex instanceof CopilotLlmException copilotEx) {
            return copilotEx;
        }

        CopilotLlmException mapped = mapInternal(ex);
        logMappedFailure(mapped.category(), ex);
        return mapped;
    }

    public CopilotErrorResponse toErrorResponse(Throwable ex) {
        if (ex instanceof CopilotLlmException copilotEx) {
            return new CopilotErrorResponse(copilotEx.userMessage(), copilotEx.category().name());
        }
        if (ex instanceof GuardrailStoreUnavailableException guardrailEx) {
            String message = guardrailEx.getMessage() == null
                ? "Service temporarily unavailable"
                : guardrailEx.getMessage();
            return new CopilotErrorResponse(message, "SERVICE_UNAVAILABLE");
        }
        if (ex instanceof IllegalArgumentException) {
            String message = ex.getMessage() == null ? "Invalid request" : ex.getMessage();
            if (isRateLimitMessage(message)) {
                return new CopilotErrorResponse(message, CopilotLlmException.Category.PROVIDER_RATE_LIMIT.name());
            }
            return new CopilotErrorResponse(message, "VALIDATION");
        }
        CopilotLlmException mapped = mapInternal(ex);
        return new CopilotErrorResponse(mapped.userMessage(), mapped.category().name());
    }

    public Duration extractRetryAfter(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof RestClientResponseException restEx) {
                assert restEx.getResponseHeaders() != null;
                Duration parsed = parseRetryAfterHeader(restEx.getResponseHeaders().getFirst("Retry-After"));
                if (parsed != null) {
                    return parsed;
                }
            }
            if (current instanceof WebClientResponseException webEx) {
                Duration parsed = parseRetryAfterHeader(webEx.getHeaders().getFirst("Retry-After"));
                if (parsed != null) {
                    return parsed;
                }
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return Duration.ofSeconds(5);
    }

    private static Duration parseRetryAfterHeader(String retryAfter) {
        if (retryAfter == null || retryAfter.isBlank()) {
            return null;
        }
        try {
            long seconds = Long.parseLong(retryAfter.trim());
            return Duration.ofSeconds(Math.max(1, seconds));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private CopilotLlmException mapInternal(Throwable ex) {
        Throwable root = rootCause(ex);
        String message = combinedMessage(ex);

        if (root instanceof CallNotPermittedException) {
            return new CopilotLlmException(
                "Copilot paused after repeated failures. Try again in about 30 seconds.",
                CopilotLlmException.Category.CIRCUIT_OPEN,
                ex
            );
        }

        if (isRateLimit(ex, message)) {
            return new CopilotLlmException(
                "AI provider rate limit reached. Wait a moment and retry.",
                CopilotLlmException.Category.PROVIDER_RATE_LIMIT,
                ex
            );
        }

        if (containsAny(message, "401", "403", "invalid api key", "incorrect api key", "unauthorized", "permission denied")) {
            return new CopilotLlmException(
                apiKeyMessage(),
                CopilotLlmException.Category.PROVIDER_AUTH,
                ex
            );
        }

        if (root instanceof NonTransientAiException || containsAny(message, "tool call validation failed", "tool_use_failed", "invalid_request_error")) {
            if (containsAny(message, "tool call", "tool_use_failed", "parameters for tool")) {
                return new CopilotLlmException(
                    "The AI couldn't run a tool for this request. Rephrase or try a simpler step.",
                    CopilotLlmException.Category.TOOL_VALIDATION,
                    ex
                );
            }
        }

        if (root instanceof ResourceAccessException
            || root instanceof ConnectException
            || root instanceof SocketTimeoutException
            || containsAny(message, "connection reset", "timed out", "timeout", "failed to connect")) {
            return new CopilotLlmException(
                "Could not reach the AI provider. Check network and API configuration.",
                CopilotLlmException.Category.NETWORK,
                ex
            );
        }

        if (containsAny(message, "api key", "apikey", "authentication", "no api key")) {
            return new CopilotLlmException(
                apiKeyMessage(),
                CopilotLlmException.Category.CONFIG,
                ex
            );
        }

        return new CopilotLlmException(
            "Something went wrong with the copilot. Please try again.",
            CopilotLlmException.Category.UNKNOWN,
            ex
        );
    }

    private void logMappedFailure(CopilotLlmException.Category category, Throwable ex) {
        if (CopilotLlmException.isOperationalFailure(category)) {
            log.info("LLM request throttled [{}]: {}", category, ex.toString());
            return;
        }
        log.warn("LLM request failed [{}]: {}", category, ex.toString());
    }

    private static boolean isRateLimit(Throwable ex, String message) {
        if (hasHttpStatus(ex, 429)) {
            return true;
        }
        return isRateLimitMessage(message);
    }

    private static boolean isRateLimitMessage(String message) {
        return containsAny(
            message.toLowerCase(Locale.ROOT),
            "429",
            "rate limit",
            "rate_limit",
            "ratelimit",
            "too many requests",
            "quota",
            "resource exhausted"
        );
    }

    private static boolean hasHttpStatus(Throwable ex, int statusCode) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof RestClientResponseException restEx && restEx.getStatusCode().value() == statusCode) {
                return true;
            }
            if (current instanceof WebClientResponseException webEx && webEx.getStatusCode().value() == statusCode) {
                return true;
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return false;
    }

    private String apiKeyMessage() {
        return "Copilot LLM API key is missing or invalid. Check GROQ_API_KEY or GEMINI_API_KEY "
            + "in copilot-service .env (must match COPILOT_LLM_PROVIDER="
            + configuredProvider
            + ").";
    }

    private static Throwable rootCause(Throwable ex) {
        Throwable current = ex;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    private static String combinedMessage(Throwable ex) {
        StringBuilder builder = new StringBuilder();
        Throwable current = ex;
        while (current != null) {
            if (current.getMessage() != null) {
                if (!builder.isEmpty()) {
                    builder.append(' ');
                }
                builder.append(current.getMessage());
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return builder.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    public record CopilotErrorResponse(String message, String category) {
    }
}
