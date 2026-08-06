package com.careerflow.userservice.webhook;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ClerkWebhookProperties.class)
public class ClerkWebhookConfiguration {
}
