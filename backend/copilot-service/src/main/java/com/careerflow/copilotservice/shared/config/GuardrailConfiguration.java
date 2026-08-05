package com.careerflow.copilotservice.shared.config;

import com.careerflow.copilotservice.agent.ConfirmationStore;
import com.careerflow.copilotservice.agent.InMemoryConfirmationStore;
import com.careerflow.copilotservice.agent.RedisConfirmationStore;
import com.careerflow.copilotservice.agent.session.ActionSessionStore;
import com.careerflow.copilotservice.agent.session.InMemoryActionSessionStore;
import com.careerflow.copilotservice.agent.session.RedisActionSessionStore;
import com.careerflow.copilotservice.shared.guardrails.InProcessRateLimiter;
import com.careerflow.copilotservice.shared.guardrails.RateLimiter;
import com.careerflow.copilotservice.shared.guardrails.RedisRateLimiter;
import com.careerflow.copilotservice.tools.IdempotencyGuard;
import com.careerflow.copilotservice.tools.InMemoryIdempotencyGuard;
import com.careerflow.copilotservice.tools.RedisIdempotencyGuard;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.EnableScheduling;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
@EnableScheduling
public class GuardrailConfiguration {

    private static final String STORE_PROPERTY = "careerflow.copilot.guardrails.store";

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "memory")
    RateLimiter memoryRateLimiter(CopilotProperties properties) {
        return new InProcessRateLimiter(properties);
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "memory")
    IdempotencyGuard memoryIdempotencyGuard() {
        return new InMemoryIdempotencyGuard();
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "memory")
    ConfirmationStore memoryConfirmationStore(CopilotProperties properties) {
        return new InMemoryConfirmationStore(properties);
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "memory")
    ActionSessionStore memoryActionSessionStore() {
        return new InMemoryActionSessionStore();
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    DefaultRedisScript<Long> rateLimitScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setResultType(Long.class);
        script.setScriptText("""
            redis.call('ZREMRANGEBYSCORE', KEYS[1], 0, ARGV[1] - ARGV[2])
            local count = redis.call('ZCARD', KEYS[1])
            if count >= tonumber(ARGV[3]) then
              return 0
            end
            redis.call('ZADD', KEYS[1], ARGV[1], ARGV[4])
            redis.call('PEXPIRE', KEYS[1], ARGV[2])
            return 1
            """);
        return script;
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    RateLimiter redisRateLimiter(
        StringRedisTemplate redisTemplate,
        DefaultRedisScript<Long> rateLimitScript,
        CopilotProperties properties,
        MeterRegistry meterRegistry
    ) {
        InProcessRateLimiter fallback = new InProcessRateLimiter(properties);
        return new RedisRateLimiter(
            redisTemplate,
            rateLimitScript,
            fallback,
            properties,
            meterRegistry
        );
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    IdempotencyGuard redisIdempotencyGuard(StringRedisTemplate redisTemplate) {
        return new RedisIdempotencyGuard(redisTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    ConfirmationStore redisConfirmationStore(StringRedisTemplate redisTemplate, CopilotProperties properties) {
        return new RedisConfirmationStore(redisTemplate, properties);
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    ActionSessionStore redisActionSessionStore(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        return new RedisActionSessionStore(redisTemplate, objectMapper);
    }
}
