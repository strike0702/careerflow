package com.careerflow.copilotservice.llm;

import java.time.Duration;
import java.util.UUID;

public class NoOpLlmQuota implements LlmQuota {

    @Override
    public String acquire() {
        return UUID.randomUUID().toString();
    }

    @Override
    public void refund(String member) {
        // no-op
    }

    @Override
    public boolean dailyBudgetExhausted() {
        return false;
    }

    @Override
    public void noteProviderRateLimit(Duration retryAfter) {
        // no-op
    }
}
