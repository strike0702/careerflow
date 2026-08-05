package com.careerflow.copilotservice.agent.temporal;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TemporalSanityGuardTest {

    @Test
    void rollsWeekdayCueForwardWhenPast() {
        Clock wednesday = Clock.fixed(Instant.parse("2026-08-05T12:00:00Z"), ZoneId.of("Asia/Kolkata"));
        TemporalSanityGuard guard = new TemporalSanityGuard(wednesday);

        LocalDate adjusted = guard.adjustPastDate(
            "schedule_interview",
            LocalDate.of(2026, 8, 4),
            LocalTime.of(10, 0),
            "WEEKDAY:MONDAY",
            ZoneId.of("Asia/Kolkata")
        );

        assertEquals(LocalDate.of(2026, 8, 10), adjusted);
    }
}
