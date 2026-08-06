package com.careerflow.userservice.webhook;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class ClerkBackendClient {

    private final RestClient restClient;
    private final ClerkWebhookProperties properties;

    public ClerkBackendClient(RestClient.Builder restClientBuilder, ClerkWebhookProperties properties) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .baseUrl(properties.getApiBaseUrl())
                .build();
    }

    public void mergePublicMetadata(String userId, Map<String, Object> publicMetadata) {
        if (!properties.isConfigured()) {
            throw new WebhookNotConfiguredException();
        }

        restClient.patch()
                .uri("/users/{userId}/metadata", userId)
                .header("Authorization", "Bearer " + properties.getSecretKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("public_metadata", publicMetadata))
                .retrieve()
                .toBodilessEntity();
    }
}
