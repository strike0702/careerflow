package com.careerflow.copilotservice.shared.guardrails;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.shared.config.GuardrailRedisKeys;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;

public class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);
    private static final long WINDOW_MILLIS = 60_000L;

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> slidingWindowScript;
    private final InProcessRateLimiter fallbackLimiter;
    private final int requestsPerMinute;
    private final Counter degradationCounter;

    public RedisRateLimiter(
        StringRedisTemplate redisTemplate,
        DefaultRedisScript<Long> slidingWindowScript,
        InProcessRateLimiter fallbackLimiter,
        CopilotProperties properties,
        MeterRegistry meterRegistry
    ) {
        this.redisTemplate = redisTemplate;
        this.slidingWindowScript = slidingWindowScript;
        this.fallbackLimiter = fallbackLimiter;
        this.requestsPerMinute = properties.getRateLimit().getRequestsPerMinute();
        this.degradationCounter = Counter.builder("copilot.guardrails.redis.degraded")
            .tag("component", "rate-limiter")
            .register(meterRegistry);
    }

    @Override
    public void checkAllowed(String userId) {
        try {
            long nowMillis = System.currentTimeMillis();
            String member = String.valueOf(System.nanoTime());
            Long allowed = redisTemplate.execute(
                slidingWindowScript,
                List.of(GuardrailRedisKeys.rateLimit(userId)),
                String.valueOf(nowMillis),
                String.valueOf(WINDOW_MILLIS),
                String.valueOf(requestsPerMinute),
                member
            );
            if (allowed == null || allowed == 0L) {
                throw new IllegalArgumentException("Rate limit exceeded. Please wait before sending more messages.");
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            degradationCounter.increment();
            log.warn("Redis rate limiter unavailable; degrading to in-process limiter for user {}", userId, ex);
            fallbackLimiter.checkAllowed(userId);
        }
    }
}
