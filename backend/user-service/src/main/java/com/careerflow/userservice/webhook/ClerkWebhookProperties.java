package com.careerflow.userservice.webhook;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "careerflow.clerk")
public class ClerkWebhookProperties {

    private String secretKey = "";
    private String apiBaseUrl = "https://api.clerk.com/v1";
    private Webhook webhook = new Webhook();

    public boolean isConfigured() {
        return secretKey != null
                && !secretKey.isBlank()
                && webhook.signingSecret != null
                && !webhook.signingSecret.isBlank();
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getApiBaseUrl() {
        return apiBaseUrl;
    }

    public void setApiBaseUrl(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl;
    }

    public Webhook getWebhook() {
        return webhook;
    }

    public void setWebhook(Webhook webhook) {
        this.webhook = webhook;
    }

    public static class Webhook {

        private String signingSecret = "";
        private String path = "/api/v1/users/webhooks/clerk";

        public String getSigningSecret() {
            return signingSecret;
        }

        public void setSigningSecret(String signingSecret) {
            this.signingSecret = signingSecret;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }
    }
}
