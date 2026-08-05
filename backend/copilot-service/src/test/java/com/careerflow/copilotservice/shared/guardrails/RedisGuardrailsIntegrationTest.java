package com.careerflow.copilotservice.shared.guardrails;

import com.careerflow.copilotservice.agent.PendingConfirmation;
import com.careerflow.copilotservice.agent.RedisConfirmationStore;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.tools.RedisIdempotencyGuard;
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

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
@Tag("redis")
class RedisGuardrailsIntegrationTest {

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
        properties.getRateLimit().setRequestsPerMinute(2);
        properties.getAgent().setConfirmationTtlSeconds(300);
    }

    @Test
    void enforcesRateLimitAcrossLimiterInstances() {
        DefaultRedisScript<Long> script = rateLimitScript();
        InProcessRateLimiter fallback = new InProcessRateLimiter(properties);
        RedisRateLimiter limiterA = new RedisRateLimiter(
            redisTemplate,
            script,
            fallback,
            properties,
            new SimpleMeterRegistry()
        );
        RedisRateLimiter limiterB = new RedisRateLimiter(
            redisTemplate,
            script,
            fallback,
            properties,
            new SimpleMeterRegistry()
        );

        assertDoesNotThrow(() -> limiterA.checkAllowed("user-shared"));
        assertDoesNotThrow(() -> limiterB.checkAllowed("user-shared"));
        assertThrows(IllegalArgumentException.class, () -> limiterA.checkAllowed("user-shared"));
    }

    @Test
    void rejectsDuplicateIdempotencyReservations() {
        RedisIdempotencyGuard guard = new RedisIdempotencyGuard(redisTemplate);

        assertTrue(guard.tryReserve("user-a", "create_application", "idem-1"));
        assertFalse(guard.tryReserve("user-a", "create_application", "idem-1"));
    }

    @Test
    void consumesConfirmationTokenExactlyOnce() throws Exception {
        RedisConfirmationStore store = new RedisConfirmationStore(redisTemplate, properties);
        PendingConfirmation created = store.create(
            "user-a",
            UUID.randomUUID(),
            "create_application",
            Map.of("companyName", "Acme"),
            "idem-1",
            "tool-call-1"
        );

        PendingConfirmation consumed = store.consume("user-a", created.token());
        assertEquals(created.token(), consumed.token());

        assertThrows(
            IllegalArgumentException.class,
            () -> store.consume("user-a", created.token())
        );
    }

    @Test
    void allowsOnlyOneConcurrentConfirmationConsumer() throws Exception {
        RedisConfirmationStore store = new RedisConfirmationStore(redisTemplate, properties);
        PendingConfirmation created = store.create(
            "user-a",
            UUID.randomUUID(),
            "update_application_status",
            Map.of("status", "INTERVIEW"),
            "idem-2",
            "tool-call-2"
        );

        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();

        Runnable consumer = () -> {
            try {
                start.await();
                store.consume("user-a", created.token());
                successes.incrementAndGet();
            } catch (IllegalArgumentException ex) {
                failures.incrementAndGet();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        };

        executor.submit(consumer);
        executor.submit(consumer);
        start.countDown();
        executor.shutdown();
        assertTrue(executor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS));

        assertEquals(1, successes.get());
        assertEquals(1, failures.get());
    }

    private static DefaultRedisScript<Long> rateLimitScript() {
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
}
