package com.careerflow.copilotservice.agent.session;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionSessionManagerTest {

    @Test
    void openAndCloseEmitMetrics() {
        InMemoryActionSessionStore store = new InMemoryActionSessionStore();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        ActionSessionManager manager = new ActionSessionManager(store, registry);
        UUID conversationId = UUID.randomUUID();

        manager.open(
            "user-a",
            conversationId,
            "schedule_interview",
            Map.of("company", "Groww"),
            List.of("scheduledAt"),
            "write_call"
        );

        assertTrue(manager.load("user-a", conversationId).isPresent());
        manager.close("user-a", conversationId, SessionCloseReason.CANCELLED);

        assertEquals(1.0, registry.counter("copilot.session.opened", "reason", "write_call").count());
        assertEquals(1.0, registry.counter("copilot.session.closed", "reason", "CANCELLED").count());
    }
}
