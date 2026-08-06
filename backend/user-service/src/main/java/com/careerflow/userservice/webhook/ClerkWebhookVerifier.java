package com.careerflow.userservice.webhook;

import com.svix.Webhook;
import com.svix.exceptions.WebhookVerificationException;
import org.springframework.stereotype.Component;

import java.net.http.HttpHeaders;

@Component
public class ClerkWebhookVerifier {

    private final ClerkWebhookProperties properties;

    public ClerkWebhookVerifier(ClerkWebhookProperties properties) {
        this.properties = properties;
    }

    public void verify(String payload, org.springframework.http.HttpHeaders springHeaders) {
        if (!properties.isConfigured()) {
            throw new WebhookNotConfiguredException();
        }

        try {
            Webhook webhook = new Webhook(properties.getWebhook().getSigningSecret());
            webhook.verify(payload, toJavaHttpHeaders(springHeaders));
        } catch (WebhookVerificationException ex) {
            throw new InvalidWebhookSignatureException("Invalid Clerk webhook signature", ex);
        }
    }

    private static HttpHeaders toJavaHttpHeaders(org.springframework.http.HttpHeaders springHeaders) {
        return HttpHeaders.of(springHeaders, (name, value) -> true);
    }
}
