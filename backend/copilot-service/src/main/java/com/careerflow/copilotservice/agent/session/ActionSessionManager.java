package com.careerflow.copilotservice.agent.session;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class ActionSessionManager {

    private final ActionSessionStore store;
    private final MeterRegistry meterRegistry;

    public ActionSessionManager(ActionSessionStore store, MeterRegistry meterRegistry) {
        this.store = store;
        this.meterRegistry = meterRegistry;
    }

    public Optional<ActionSession> load(String userId, UUID conversationId) {
        return store.load(userId, conversationId);
    }

    public ActionSession open(
        String userId,
        UUID conversationId,
        String toolName,
        Map<String, Object> collectedArgs,
        List<String> missingSlots,
        String openReason
    ) {
        ActionSession session = InMemoryActionSessionStore.withDefaultTtl(
            toolName,
            collectedArgs,
            missingSlots,
            List.of(),
            1,
            null,
            openReason,
            conversationId
        );
        store.save(userId, conversationId, session);
        meterRegistry.counter("copilot.session.opened", "reason", openReason).increment();
        return session;
    }

    public ActionSession update(
        String userId,
        ActionSession existing,
        Map<String, Object> collectedArgs,
        List<String> missingSlots,
        String lastQuestion
    ) {
        ActionSession updated = new ActionSession(
            existing.sessionId(),
            existing.toolName(),
            Map.copyOf(collectedArgs),
            List.copyOf(missingSlots),
            existing.askedSlots(),
            existing.rounds() + (missingSlots.isEmpty() ? 0 : 1),
            lastQuestion,
            existing.openReason(),
            existing.conversationId(),
            existing.openedAt(),
            existing.expiresAt()
        );
        store.save(userId, existing.conversationId(), updated);
        return updated;
    }

    public void close(String userId, UUID conversationId, SessionCloseReason reason) {
        store.clear(userId, conversationId);
        meterRegistry.counter("copilot.session.closed", "reason", reason.name()).increment();
    }

    public Map<String, Object> mergeArgs(ActionSession session, Map<String, Object> newArgs) {
        LinkedHashMap<String, Object> merged = new LinkedHashMap<>(session.collectedArgs());
        if (newArgs != null) {
            for (Map.Entry<String, Object> entry : newArgs.entrySet()) {
                if (entry.getValue() != null) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return Map.copyOf(merged);
    }
}
