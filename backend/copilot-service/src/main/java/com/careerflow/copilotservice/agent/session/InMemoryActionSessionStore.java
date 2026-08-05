package com.careerflow.copilotservice.agent.session;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryActionSessionStore implements ActionSessionStore {

    private static final Duration TTL = Duration.ofMinutes(15);

    private final Map<String, ActionSession> store = new ConcurrentHashMap<>();

    @Override
    public void save(String userId, UUID conversationId, ActionSession session) {
        store.put(key(userId, conversationId), session);
    }

    @Override
    public Optional<ActionSession> load(String userId, UUID conversationId) {
        ActionSession session = store.get(key(userId, conversationId));
        if (session == null) {
            return Optional.empty();
        }
        if (session.expiresAt().isBefore(Instant.now())) {
            store.remove(key(userId, conversationId));
            return Optional.empty();
        }
        return Optional.of(session);
    }

    @Override
    public void clear(String userId, UUID conversationId) {
        store.remove(key(userId, conversationId));
    }

    private String key(String userId, UUID conversationId) {
        return userId + ":" + conversationId;
    }

    public static ActionSession withDefaultTtl(
        String toolName,
        Map<String, Object> collectedArgs,
        List<String> missingSlots,
        List<String> askedSlots,
        int rounds,
        String lastQuestion,
        String openReason,
        UUID conversationId
    ) {
        Instant now = Instant.now();
        return new ActionSession(
            UUID.randomUUID().toString(),
            toolName,
            collectedArgs,
            missingSlots,
            askedSlots,
            rounds,
            lastQuestion,
            openReason,
            conversationId,
            now,
            now.plus(TTL)
        );
    }
}
