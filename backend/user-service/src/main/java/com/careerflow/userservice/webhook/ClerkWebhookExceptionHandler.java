package com.careerflow.userservice.webhook;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ClerkWebhookController.class)
public class ClerkWebhookExceptionHandler {

    @ExceptionHandler(InvalidWebhookSignatureException.class)
    public ProblemDetail handleInvalidSignature(InvalidWebhookSignatureException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(WebhookNotConfiguredException.class)
    public ProblemDetail handleNotConfigured(WebhookNotConfiguredException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }
}
