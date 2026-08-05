package com.careerflow.copilotservice.tools;

public interface IdempotencyGuard {

    /**
     * Atomically reserves an idempotency slot for a write tool call.
     *
     * @return true when reserved; false when the same key was already reserved
     */
    boolean tryReserve(String userId, String toolName, String idempotencyKey);

    void release(String userId, String toolName, String idempotencyKey);
}
