package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

@Configuration
public class LlmQuotaConfiguration {

    private static final String STORE_PROPERTY = "careerflow.copilot.guardrails.store";

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "memory")
    LlmQuota memoryLlmQuota(CopilotProperties properties) {
        if (!properties.activeQuota().isEnabled()) {
            return new NoOpLlmQuota();
        }
        return new InProcessLlmQuota(properties.activeQuota());
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    DefaultRedisScript<Long> llmQuotaAcquireScript() {
        return RedisLlmQuota.acquireScript();
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    DefaultRedisScript<Long> llmQuotaRefundScript() {
        return RedisLlmQuota.refundScript();
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    LlmQuota redisLlmQuota(
        StringRedisTemplate redisTemplate,
        DefaultRedisScript<Long> llmQuotaAcquireScript,
        DefaultRedisScript<Long> llmQuotaRefundScript,
        CopilotProperties properties,
        MeterRegistry meterRegistry
    ) {
        if (!properties.activeQuota().isEnabled()) {
            return new NoOpLlmQuota();
        }
        InProcessLlmQuota fallback = new InProcessLlmQuota(properties.activeQuota());
        return new RedisLlmQuota(
            redisTemplate,
            llmQuotaAcquireScript,
            llmQuotaRefundScript,
            fallback,
            properties,
            meterRegistry
        );
    }
}
