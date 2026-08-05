package com.careerflow.copilotservice.llm;

import java.time.Duration;

public interface LlmQuota {

    /**
     * Reserves one upstream LLM request slot, waiting up to the configured max-wait.
     *
     * @return opaque member id for {@link #refund(String)}
     */
    String acquire();

    void refund(String member);

    /**
     * Read-only check: daily budget already exhausted (does not consume a slot).
     */
    boolean dailyBudgetExhausted();

    void noteProviderRateLimit(Duration retryAfter);
}
