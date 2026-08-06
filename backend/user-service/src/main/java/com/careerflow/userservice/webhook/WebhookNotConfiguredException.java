package com.careerflow.userservice.webhook;

public class WebhookNotConfiguredException extends RuntimeException {

    public WebhookNotConfiguredException() {
        super("Clerk webhook is not configured. Set CLERK_SECRET_KEY and CLERK_WEBHOOK_SIGNING_SECRET.");
    }
}
