package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
@Tag("redis")
class RedisLlmQuotaIntegrationTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
        .withExposedPorts(6379);

    private StringRedisTemplate redisTemplate;
    private CopilotProperties properties;

    @BeforeEach
    void setUp() {
        LettuceConnectionFactory connectionFactory = new LettuceConnectionFactory(
            redis.getHost(),
            redis.getMappedPort(6379)
        );
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
        redisTemplate.getConnectionFactory().getConnection().serverCommands().flushAll();

        properties = new CopilotProperties();
        properties.getLlm().setProvider("groq");
        properties.getGroq().getQuota().setRequestsPerMinute(2);
        properties.getGroq().getQuota().setRequestsPerDay(3);
        properties.getGroq().getQuota().setMaxWait(Duration.ofMillis(100));
    }

    @Test
    void enforcesSharedBudgetAcrossQuotaInstances() {
        RedisLlmQuota quotaA = createQuota();
        RedisLlmQuota quotaB = createQuota();

        assertDoesNotThrow(quotaA::acquire);
        assertDoesNotThrow(quotaB::acquire);
        assertThrows(CopilotLlmException.class, quotaA::acquire);
    }

    @Test
    void dailyBudgetBlocksWithoutConsumingMinuteSlot() {
        RedisLlmQuota quota = createQuota();
        String rpdKey = rpdKey();

        redisTemplate.opsForValue().set(rpdKey, "3");

        assertTrue(quota.dailyBudgetExhausted());
        assertThrows(CopilotLlmException.class, quota::acquire);
    }

    @Test
    void providerCooldownBlocksImmediately() {
        RedisLlmQuota quota = createQuota();
        quota.noteProviderRateLimit(Duration.ofSeconds(30));

        assertTrue(quota.dailyBudgetExhausted());
        assertThrows(CopilotLlmException.class, quota::acquire);
    }

    private RedisLlmQuota createQuota() {
        InProcessLlmQuota fallback = new InProcessLlmQuota(properties.getGroq().getQuota());
        return new RedisLlmQuota(
            redisTemplate,
            RedisLlmQuota.acquireScript(),
            RedisLlmQuota.refundScript(),
            fallback,
            properties,
            new SimpleMeterRegistry()
        );
    }

    private String rpdKey() {
        String utcDay = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.BASIC_ISO_DATE);
        return "copilot:llm:groq:rpd:" + utcDay;
    }
}
