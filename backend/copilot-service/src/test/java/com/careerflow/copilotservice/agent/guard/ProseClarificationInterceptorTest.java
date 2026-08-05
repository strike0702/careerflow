package com.careerflow.copilotservice.agent.guard;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProseClarificationInterceptorTest {

    private final ProseClarificationInterceptor interceptor = new ProseClarificationInterceptor();

    @Test
    void detectsTableStyleWriteClarification() {
        String prose = """
            Sure! I can set up a new interview for your Rupeek application.

            To create the interview I'll need a few more details:

            Detail\tWhat I need from you
            Time\tThe local time on Saturday (e.g., 10:00 am, 2:30 pm).
            Round type\tPhone screen, technical, behavioral, etc. (optional).

            Once I have the time, I'll locate your Rupeek application and schedule the interview for you.
            """;

        assertTrue(interceptor.isProseClarification(prose));
    }

    @Test
    void ignoresPlainSuccessMessage() {
        assertFalse(interceptor.isProseClarification("Interview scheduled for Rupeek on Saturday at 7pm."));
    }
}
