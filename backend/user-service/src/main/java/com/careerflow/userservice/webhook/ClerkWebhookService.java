package com.careerflow.userservice.webhook;

import com.careerflow.common.security.SecurityConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Map;

@Service
public class ClerkWebhookService {

    private static final Logger log = LoggerFactory.getLogger(ClerkWebhookService.class);
    private static final String USER_CREATED_EVENT = "user.created";
    private static final String DEFAULT_ROLE = "CANDIDATE";

    private final ClerkBackendClient clerkBackendClient;
    private final ObjectMapper objectMapper;

    public ClerkWebhookService(ClerkBackendClient clerkBackendClient, ObjectMapper objectMapper) {
        this.clerkBackendClient = clerkBackendClient;
        this.objectMapper = objectMapper;
    }

    public void handleVerifiedPayload(String payload) {
        JsonNode root = parsePayload(payload);
        String eventType = root.path("type").asText("");

        if (!USER_CREATED_EVENT.equals(eventType)) {
            log.debug("Ignoring Clerk webhook event type={}", eventType);
            return;
        }

        JsonNode userNode = root.path("data");
        String userId = textOrNull(userNode.path("id"));
        if (userId == null) {
            throw new IllegalArgumentException("Clerk user.created webhook missing data.id");
        }

        JsonNode publicMetadata = userNode.path("public_metadata");
        if (hasRole(publicMetadata)) {
            log.info("Clerk user {} already has role metadata; skipping default assignment", userId);
            return;
        }

        clerkBackendClient.mergePublicMetadata(userId, Map.of(SecurityConstants.ROLE_CLAIM, DEFAULT_ROLE));
        log.info("Assigned default role {} to Clerk user {}", DEFAULT_ROLE, userId);
    }

    private JsonNode parsePayload(String payload) {
        try {
            return objectMapper.readTree(payload);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Invalid Clerk webhook JSON payload", ex);
        }
    }

    private static boolean hasRole(JsonNode publicMetadata) {
        if (publicMetadata == null || publicMetadata.isMissingNode() || publicMetadata.isNull()) {
            return false;
        }
        JsonNode roleNode = publicMetadata.path(SecurityConstants.ROLE_CLAIM);
        return roleNode.isTextual() && !roleNode.asText().isBlank();
    }

    private static String textOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asText(null);
        return value == null || value.isBlank() ? null : value;
    }
}
