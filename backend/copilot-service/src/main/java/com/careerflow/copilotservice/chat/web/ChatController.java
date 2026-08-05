package com.careerflow.copilotservice.chat.web;

import com.careerflow.copilotservice.agent.AgentOrchestrator;
import com.careerflow.copilotservice.chat.dto.ChatRequest;
import com.careerflow.copilotservice.llm.CopilotLlmException;
import com.careerflow.copilotservice.llm.LlmFailureMapper;
import com.careerflow.copilotservice.llm.LlmQuota;
import com.careerflow.copilotservice.shared.guardrails.RateLimiter;
import com.careerflow.copilotservice.shared.guardrails.PromptInjectionGuard;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/v1/copilot")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final AgentOrchestrator agentOrchestrator;
    private final RateLimiter rateLimiter;
    private final PromptInjectionGuard promptInjectionGuard;
    private final ObjectMapper objectMapper;
    private final LlmFailureMapper failureMapper;
    private final LlmQuota llmQuota;
    private final ExecutorService executor;

    public ChatController(
        AgentOrchestrator agentOrchestrator,
        RateLimiter rateLimiter,
        PromptInjectionGuard promptInjectionGuard,
        ObjectMapper objectMapper,
        LlmFailureMapper failureMapper,
        LlmQuota llmQuota
    ) {
        this.agentOrchestrator = agentOrchestrator;
        this.rateLimiter = rateLimiter;
        this.promptInjectionGuard = promptInjectionGuard;
        this.objectMapper = objectMapper;
        this.failureMapper = failureMapper;
        this.llmQuota = llmQuota;
        this.executor = new DelegatingSecurityContextExecutorService(
            Executors.newVirtualThreadPerTaskExecutor()
        );
    }

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chat(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody ChatRequest request
    ) {
        rateLimiter.checkAllowed(jwt.getSubject());
        if (llmQuota.dailyBudgetExhausted()) {
            throw new CopilotLlmException(
                "Daily AI quota reached for this application. Try again tomorrow.",
                CopilotLlmException.Category.PROVIDER_RATE_LIMIT,
                null
            );
        }
        if (request.message() != null) {
            promptInjectionGuard.inspect(request.message());
        }

        SseEmitter emitter = new SseEmitter(120_000L);
        executor.execute(() -> runChat(jwt.getSubject(), request, emitter));
        return emitter;
    }

    private void runChat(String userId, ChatRequest request, SseEmitter emitter) {
        try {
            agentOrchestrator.handleChat(
                userId,
                request.conversationId(),
                request.message(),
                request.confirmationToken(),
                request.idempotencyKey(),
                request.timezone(),
                event -> sendEvent(emitter, event)
            );
            emitter.complete();
        } catch (Exception ex) {
            logChatFailure(userId, ex);
            LlmFailureMapper.CopilotErrorResponse error = failureMapper.toErrorResponse(ex);
            sendEvent(emitter, Map.of(
                "type", "error",
                "data", errorPayload(error)
            ));
            emitter.complete();
        }
    }

    private void logChatFailure(String userId, Exception ex) {
        if (ex instanceof CopilotLlmException copilotEx
            && CopilotLlmException.isOperationalFailure(copilotEx.category())) {
            log.info("Copilot chat throttled for user {} [{}]: {}", userId, copilotEx.category(), copilotEx.userMessage());
            return;
        }
        if (ex instanceof IllegalArgumentException illegalEx) {
            String message = illegalEx.getMessage() == null ? "" : illegalEx.getMessage().toLowerCase();
            if (message.contains("rate limit")) {
                log.info("Copilot chat rate limited for user {}: {}", userId, illegalEx.getMessage());
                return;
            }
        }
        log.warn("Copilot chat failed for user {}", userId, ex);
    }

    private Map<String, Object> errorPayload(LlmFailureMapper.CopilotErrorResponse error) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("message", error.message());
        payload.put("category", error.category());
        return payload;
    }

    private void sendEvent(SseEmitter emitter, Map<String, Object> event) {
        try {
            String type = String.valueOf(event.get("type"));
            Object data = event.get("data");
            emitter.send(SseEmitter.event()
                .name(type)
                .data(objectMapper.writeValueAsString(data)));
        } catch (IOException ex) {
            emitter.completeWithError(ex);
        }
    }
}
