package com.careerflow.copilotservice.agent.guard;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CapabilityDenialGuardTest {

    private final CapabilityDenialGuard guard = new CapabilityDenialGuard();

    @Test
    void detectsCapabilityDenial() {
        assertTrue(guard.isCapabilityDenial("I don't have the ability to create interview entries."));
    }

    @Test
    void ignoresNormalAnswers() {
        assertFalse(guard.isCapabilityDenial("Your interview is scheduled for Friday at 3pm."));
    }
}
