package com.careerflow.copilotservice.shared.guardrails;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InProcessRateLimiter implements RateLimiter {

    private static final int WINDOW_SECONDS = 60;

    private final int requestsPerMinute;
    private final Map<String, Deque<Instant>> requestLog = new ConcurrentHashMap<>();

    public InProcessRateLimiter(CopilotProperties properties) {
        this.requestsPerMinute = properties.getRateLimit().getRequestsPerMinute();
    }

    @Override
    public void checkAllowed(String userId) {
        Deque<Instant> timestamps = requestLog.computeIfAbsent(userId, key -> new ArrayDeque<>());
        synchronized (timestamps) {
            Instant cutoff = Instant.now().minusSeconds(WINDOW_SECONDS);
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= requestsPerMinute) {
                throw new IllegalArgumentException("Rate limit exceeded. Please wait before sending more messages.");
            }
            timestamps.addLast(Instant.now());
        }
        requestLog.putIfAbsent(userId, timestamps);
    }

    @Scheduled(fixedRate = 300_000)
    void evictInactiveUsers() {
        Instant cutoff = Instant.now().minusSeconds(WINDOW_SECONDS);
        requestLog.entrySet().removeIf(entry -> {
            Deque<Instant> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
                    deque.removeFirst();
                }
                return deque.isEmpty();
            }
        });
    }
}
