package com.careerflow.userservice.webhook;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/webhooks")
public class ClerkWebhookController {

    private final ClerkWebhookVerifier clerkWebhookVerifier;
    private final ClerkWebhookService clerkWebhookService;

    public ClerkWebhookController(
            ClerkWebhookVerifier clerkWebhookVerifier,
            ClerkWebhookService clerkWebhookService) {
        this.clerkWebhookVerifier = clerkWebhookVerifier;
        this.clerkWebhookService = clerkWebhookService;
    }

    @PostMapping("/clerk")
    public ResponseEntity<Void> handleClerkWebhook(
            @RequestBody String payload,
            @RequestHeader HttpHeaders headers) {
        clerkWebhookVerifier.verify(payload, headers);
        clerkWebhookService.handleVerifiedPayload(payload);
        return ResponseEntity.noContent().build();
    }
}
