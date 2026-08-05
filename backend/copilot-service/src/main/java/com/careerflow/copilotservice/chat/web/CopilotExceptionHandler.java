package com.careerflow.copilotservice.chat.web;

import com.careerflow.copilotservice.llm.CopilotLlmException;
import com.careerflow.copilotservice.llm.LlmFailureMapper;
import com.careerflow.copilotservice.shared.guardrails.GuardrailStoreUnavailableException;
import com.careerflow.copilotservice.stt.web.SttController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice(basePackageClasses = { ChatController.class, SttController.class })
public class CopilotExceptionHandler {

    private final LlmFailureMapper failureMapper;

    public CopilotExceptionHandler(LlmFailureMapper failureMapper) {
        this.failureMapper = failureMapper;
    }

    @ExceptionHandler(CopilotLlmException.class)
    public ResponseEntity<LlmFailureMapper.CopilotErrorResponse> handleCopilotLlm(CopilotLlmException ex) {
        LlmFailureMapper.CopilotErrorResponse body = failureMapper.toErrorResponse(ex);
        HttpStatus status = CopilotLlmException.Category.PROVIDER_RATE_LIMIT == ex.category()
            ? HttpStatus.TOO_MANY_REQUESTS
            : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(body);
    }

    @ExceptionHandler(GuardrailStoreUnavailableException.class)
    public ResponseEntity<LlmFailureMapper.CopilotErrorResponse> handleGuardrailUnavailable(
        GuardrailStoreUnavailableException ex
    ) {
        LlmFailureMapper.CopilotErrorResponse body = failureMapper.toErrorResponse(ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<LlmFailureMapper.CopilotErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        LlmFailureMapper.CopilotErrorResponse body = new LlmFailureMapper.CopilotErrorResponse(
            "Audio file exceeds maximum upload size",
            "VALIDATION"
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<LlmFailureMapper.CopilotErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        LlmFailureMapper.CopilotErrorResponse body = failureMapper.toErrorResponse(ex);
        HttpStatus status = isRateLimit(body) ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(body);
    }

    private static boolean isRateLimit(LlmFailureMapper.CopilotErrorResponse body) {
        return CopilotLlmException.Category.PROVIDER_RATE_LIMIT.name().equals(body.category())
            || "RATE_LIMIT".equals(body.category())
            || (body.message() != null && body.message().toLowerCase().contains("rate limit"));
    }
}
