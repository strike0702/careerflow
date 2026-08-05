package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;

import java.time.Duration;
import java.util.UUID;

public class InProcessLlmQuota implements LlmQuota {

    private final RateLimiter rateLimiter;

    public InProcessLlmQuota(CopilotProperties.QuotaProperties quota) {
        RateLimiterConfig config = RateLimiterConfig.custom()
            .limitForPeriod(quota.getRequestsPerMinute())
            .limitRefreshPeriod(Duration.ofSeconds(60))
            .timeoutDuration(quota.getMaxWait())
            .build();
        this.rateLimiter = RateLimiter.of("copilot-llm-quota-fallback", config);
    }

    @Override
    public String acquire() {
        try {
            RateLimiter.waitForPermission(rateLimiter);
            return UUID.randomUUID().toString();
        } catch (RequestNotPermitted ex) {
            throw quotaExceeded("Shared AI quota reached. Wait a moment and retry.");
        }
    }

    @Override
    public void refund(String member) {
        // Resilience4j does not support refunding consumed permits.
    }

    @Override
    public boolean dailyBudgetExhausted() {
        return false;
    }

    @Override
    public void noteProviderRateLimit(Duration retryAfter) {
        // Per-JVM fallback has no cluster-wide cooldown.
    }

    static CopilotLlmException quotaExceeded(String message) {
        return new CopilotLlmException(
            message,
            CopilotLlmException.Category.PROVIDER_RATE_LIMIT,
            null
        );
    }
}
