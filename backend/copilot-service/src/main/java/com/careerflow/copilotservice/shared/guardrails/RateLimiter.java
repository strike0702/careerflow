package com.careerflow.copilotservice.shared.guardrails;

public interface RateLimiter {

    void checkAllowed(String userId);
}
