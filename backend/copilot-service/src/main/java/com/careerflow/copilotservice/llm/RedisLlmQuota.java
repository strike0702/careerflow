package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.shared.config.GuardrailRedisKeys;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class RedisLlmQuota implements LlmQuota {

    private static final Logger log = LoggerFactory.getLogger(RedisLlmQuota.class);
    private static final long WINDOW_MILLIS = 60_000L;
        private static final Duration DEFAULT_COOLDOWN = Duration.ofSeconds(5);

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> acquireScript;
    private final DefaultRedisScript<Long> refundScript;
    private final InProcessLlmQuota fallbackQuota;
    private final String providerKey;
    private final CopilotProperties.QuotaProperties quota;
    private final Counter acquiredCounter;
    private final Counter degradationCounter;
    private final Timer waitedTimer;
    private final MeterRegistry meterRegistry;

    public RedisLlmQuota(
        StringRedisTemplate redisTemplate,
        DefaultRedisScript<Long> acquireScript,
        DefaultRedisScript<Long> refundScript,
        InProcessLlmQuota fallbackQuota,
        CopilotProperties properties,
        MeterRegistry meterRegistry
    ) {
        this.redisTemplate = redisTemplate;
        this.acquireScript = acquireScript;
        this.refundScript = refundScript;
        this.fallbackQuota = fallbackQuota;
        this.providerKey = properties.activeProviderKey();
        this.quota = properties.activeQuota();
        this.acquiredCounter = Counter.builder("copilot.llm.quota.acquired")
            .tag("provider", providerKey)
            .register(meterRegistry);
        this.degradationCounter = Counter.builder("copilot.guardrails.redis.degraded")
            .tag("component", "llm-quota")
            .register(meterRegistry);
        this.waitedTimer = Timer.builder("copilot.llm.quota.waited")
            .tag("provider", providerKey)
            .register(meterRegistry);
        this.meterRegistry = meterRegistry;
    }

    @Override
    public String acquire() {
        try {
            return acquireFromRedis();
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            degradationCounter.increment();
            log.warn("Redis LLM quota unavailable; degrading to in-process limiter", ex);
            return fallbackQuota.acquire();
        }
    }

    @Override
    public void refund(String member) {
        if (member == null || member.isBlank()) {
            return;
        }
        try {
            redisTemplate.execute(
                refundScript,
                List.of(rpmKey(), rpdKey()),
                member
            );
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            log.debug("Could not refund LLM quota slot in Redis", ex);
        }
    }

    @Override
    public boolean dailyBudgetExhausted() {
        try {
            if (redisTemplate.hasKey(cooldownKey())) {
                return true;
            }
            String count = redisTemplate.opsForValue().get(rpdKey());
            return count != null && Long.parseLong(count) >= quota.getRequestsPerDay();
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            return false;
        }
    }

    @Override
    public void noteProviderRateLimit(Duration retryAfter) {
        Duration effective = retryAfter == null || retryAfter.isZero() || retryAfter.isNegative()
            ? DEFAULT_COOLDOWN
            : retryAfter;
        try {
            redisTemplate.opsForValue().set(cooldownKey(), "1", effective);
        } catch (RedisConnectionFailureException | QueryTimeoutException ex) {
            log.debug("Could not set provider cooldown in Redis", ex);
        }
    }

    private String acquireFromRedis() {
        String member = UUID.randomUUID().toString();
        long deadline = System.currentTimeMillis() + quota.getMaxWait().toMillis();
        long totalWaitMs = 0L;

        while (true) {
            long nowMillis = System.currentTimeMillis();
            Long result = redisTemplate.execute(
                acquireScript,
                List.of(rpmKey(), rpdKey(), cooldownKey()),
                String.valueOf(nowMillis),
                String.valueOf(WINDOW_MILLIS),
                String.valueOf(quota.getRequestsPerMinute()),
                String.valueOf(quota.getRequestsPerDay()),
                member
            );

            if (result == null) {
                throw InProcessLlmQuota.quotaExceeded("Shared AI quota reached. Wait a moment and retry.");
            }
            if (result == 0L) {
                if (totalWaitMs > 0) {
                    waitedTimer.record(totalWaitMs, TimeUnit.MILLISECONDS);
                }
                acquiredCounter.increment();
                return member;
            }
            if (result == -1L) {
                reject("cooldown");
                throw InProcessLlmQuota.quotaExceeded(
                    "AI provider is temporarily throttled. Wait a moment and retry."
                );
            }
            if (result == -2L) {
                reject("rpd");
                throw InProcessLlmQuota.quotaExceeded(
                    "Daily AI quota reached for this application. Try again tomorrow."
                );
            }

            if (nowMillis + result > deadline) {
                reject("rpm");
                throw InProcessLlmQuota.quotaExceeded("Shared AI quota reached. Wait a moment and retry.");
            }

            try {
                Thread.sleep(result);
                totalWaitMs += result;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                reject("rpm");
                throw InProcessLlmQuota.quotaExceeded("Shared AI quota reached. Wait a moment and retry.");
            }
        }
    }

    private void reject(String reason) {
        meterRegistry.counter(
            "copilot.llm.quota.rejected",
            "provider", providerKey,
            "reason", reason
        ).increment();
    }

    private String rpmKey() {
        return GuardrailRedisKeys.llmRpm(providerKey);
    }

    private String rpdKey() {
        String utcDay = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.BASIC_ISO_DATE);
        return GuardrailRedisKeys.llmRpd(providerKey, utcDay);
    }

    private String cooldownKey() {
        return GuardrailRedisKeys.llmCooldown(providerKey);
    }

    static DefaultRedisScript<Long> acquireScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setResultType(Long.class);
        script.setScriptText("""
            if redis.call('EXISTS', KEYS[3]) == 1 then return -1 end
            redis.call('ZREMRANGEBYSCORE', KEYS[1], 0, ARGV[1] - ARGV[2])
            if tonumber(redis.call('GET', KEYS[2]) or 0) >= tonumber(ARGV[4]) then return -2 end
            if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[3]) then
              local oldest = redis.call('ZRANGE', KEYS[1], 0, 0, 'WITHSCORES')
              if oldest[2] == nil then return 1000 end
              return math.max(1, ARGV[2] - (ARGV[1] - oldest[2]))
            end
            redis.call('ZADD', KEYS[1], ARGV[1], ARGV[5])
            redis.call('PEXPIRE', KEYS[1], ARGV[2])
            redis.call('INCR', KEYS[2])
            redis.call('EXPIRE', KEYS[2], 90000, 'NX')
            return 0
            """);
        return script;
    }

    static DefaultRedisScript<Long> refundScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setResultType(Long.class);
        script.setScriptText("""
            redis.call('ZREM', KEYS[1], ARGV[1])
            local count = redis.call('DECR', KEYS[2])
            if count < 0 then redis.call('SET', KEYS[2], 0) end
            return 1
            """);
        return script;
    }
}
