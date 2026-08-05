package com.careerflow.copilotservice.agent.session;

import java.util.Optional;
import java.util.UUID;

public interface ActionSessionStore {

    void save(String userId, UUID conversationId, ActionSession session);

    Optional<ActionSession> load(String userId, UUID conversationId);

    void clear(String userId, UUID conversationId);
}
