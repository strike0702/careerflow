package com.careerflow.copilotservice.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserMutationHeuristicTest {

    @Test
    void detectsScheduleWriteIntent() {
        assertTrue(UserMutationHeuristic.impliesWriteIntent(
            "from my grow application schedule a interview round for Friday at 7:00 a.m."
        ));
    }

    @Test
    void detectsSaturdayScheduleWriteIntent() {
        assertTrue(UserMutationHeuristic.impliesWriteIntent(
            "please schedule a interview round for rupeek on saturday"
        ));
    }

    @Test
    void detectsClarificationFollowUpAsWriteIntent() {
        assertTrue(UserMutationHeuristic.impliesWriteIntent("it's a technical round and the mode is remote"));
    }

    @Test
    void ignoresUnrelatedSmallTalk() {
        assertFalse(UserMutationHeuristic.impliesWriteIntent("thanks, that helps"));
    }
}
