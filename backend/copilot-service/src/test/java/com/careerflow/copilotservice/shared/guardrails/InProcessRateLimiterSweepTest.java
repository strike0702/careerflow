package com.careerflow.copilotservice.shared.guardrails;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class InProcessRateLimiterSweepTest {

    @Test
    void evictsInactiveUsersAfterWindowExpires() throws Exception {
        CopilotProperties properties = new CopilotProperties();
        properties.getRateLimit().setRequestsPerMinute(2);
        InProcessRateLimiter limiter = new InProcessRateLimiter(properties);

        Field requestLogField = InProcessRateLimiter.class.getDeclaredField("requestLog");
        requestLogField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Deque<Instant>> requestLog = (Map<String, Deque<Instant>>) requestLogField.get(limiter);

        Deque<Instant> staleEntries = new ArrayDeque<>();
        staleEntries.addLast(Instant.now().minusSeconds(120));
        requestLog.put("inactive-user", staleEntries);

        limiter.evictInactiveUsers();

        assertFalse(requestLog.containsKey("inactive-user"));
    }

    @Test
    void reAttachesDequeAfterEvictionRace() throws Exception {
        CopilotProperties properties = new CopilotProperties();
        properties.getRateLimit().setRequestsPerMinute(2);
        InProcessRateLimiter limiter = new InProcessRateLimiter(properties);

        Field requestLogField = InProcessRateLimiter.class.getDeclaredField("requestLog");
        requestLogField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Deque<Instant>> requestLog = (Map<String, Deque<Instant>>) requestLogField.get(limiter);

        Deque<Instant> emptyDeque = new ArrayDeque<>();
        requestLog.put("user-1", emptyDeque);

        assertDoesNotThrow(() -> limiter.checkAllowed("user-1"));
        assertFalse(requestLog.isEmpty());
    }
}
