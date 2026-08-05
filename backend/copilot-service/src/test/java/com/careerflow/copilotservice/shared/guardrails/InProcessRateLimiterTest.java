package com.careerflow.copilotservice.shared.guardrails;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InProcessRateLimiterTest {

    @Test
    void blocksWhenLimitExceeded() {
        CopilotProperties properties = new CopilotProperties();
        properties.getRateLimit().setRequestsPerMinute(2);
        InProcessRateLimiter limiter = new InProcessRateLimiter(properties);

        assertDoesNotThrow(() -> limiter.checkAllowed("user-1"));
        assertDoesNotThrow(() -> limiter.checkAllowed("user-1"));
        assertThrows(IllegalArgumentException.class, () -> limiter.checkAllowed("user-1"));
    }
}
