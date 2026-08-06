package com.careerflow.userservice.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class ClerkWebhookServiceTest {

    @Mock
    private ClerkBackendClient clerkBackendClient;

    private ClerkWebhookService clerkWebhookService;

    @BeforeEach
    void setUp() {
        clerkWebhookService = new ClerkWebhookService(clerkBackendClient, new ObjectMapper());
    }

    @Test
    void assignsDefaultRoleOnUserCreated() {
        String payload = """
            {
              "type": "user.created",
              "data": {
                "id": "user_123",
                "public_metadata": {}
              }
            }
            """;

        clerkWebhookService.handleVerifiedPayload(payload);

        verify(clerkBackendClient).mergePublicMetadata("user_123", Map.of("role", "CANDIDATE"));
    }

    @Test
    void skipsWhenRoleAlreadyPresent() {
        String payload = """
            {
              "type": "user.created",
              "data": {
                "id": "user_123",
                "public_metadata": {
                  "role": "ADMIN"
                }
              }
            }
            """;

        clerkWebhookService.handleVerifiedPayload(payload);

        verifyNoInteractions(clerkBackendClient);
    }

    @Test
    void ignoresOtherEventTypes() {
        clerkWebhookService.handleVerifiedPayload("""
            {
              "type": "session.created",
              "data": {
                "id": "sess_123"
              }
            }
            """);

        verifyNoInteractions(clerkBackendClient);
    }
}
