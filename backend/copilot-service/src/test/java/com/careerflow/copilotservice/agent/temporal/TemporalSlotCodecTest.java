package com.careerflow.copilotservice.agent.temporal;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemporalSlotCodecTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Test
    void decomposeBareLocalDateTime() {
        LocalDateTimeParts parts = TemporalSlotCodec.decompose("2026-08-07T17:00:00", IST);

        assertEquals(LocalDate.of(2026, 8, 7), parts.date());
        assertEquals(LocalTime.of(17, 0), parts.time());
    }

    @Test
    void decomposeUtcSuffixAsInstantInUserZone() {
        LocalDateTimeParts parts = TemporalSlotCodec.decompose("2026-08-07T11:30:00Z", IST);

        assertEquals(LocalDate.of(2026, 8, 7), parts.date());
        assertEquals(LocalTime.of(17, 0), parts.time());
    }

    @Test
    void decomposeExplicitOffset() {
        LocalDateTimeParts parts = TemporalSlotCodec.decompose("2026-08-07T17:00:00+05:30", IST);

        assertEquals(LocalDate.of(2026, 8, 7), parts.date());
        assertEquals(LocalTime.of(17, 0), parts.time());
    }

    @Test
    void decomposeDateOnly() {
        LocalDateTimeParts parts = TemporalSlotCodec.decompose("2026-08-07", IST);

        assertEquals(LocalDate.of(2026, 8, 7), parts.date());
        assertNull(parts.time());
    }

    @Test
    void composeAndDecomposeRoundTrip() {
        LocalDate date = LocalDate.of(2026, 8, 7);
        LocalTime time = LocalTime.of(17, 0);
        Instant instant = TemporalSlotCodec.compose(date, time, IST);

        assertEquals("2026-08-07T11:30:00Z", instant.toString());

        LocalDateTimeParts parts = TemporalSlotCodec.decompose(instant.toString(), IST);
        assertEquals(date, parts.date());
        assertEquals(time, parts.time());
    }

    @Test
    void localWallClockRoundTripIsIdempotent() {
        String local = "2026-08-07T17:00:00";
        LocalDateTimeParts first = TemporalSlotCodec.decompose(local, IST);
        Instant instant = TemporalSlotCodec.compose(first.date(), first.time(), IST);
        LocalDateTimeParts second = TemporalSlotCodec.decompose(instant.toString(), IST);

        assertEquals(first.date(), second.date());
        assertEquals(first.time(), second.time());
    }

    @Test
    void emptyInputReturnsEmptyParts() {
        LocalDateTimeParts parts = TemporalSlotCodec.decompose("  ", IST);

        assertFalse(parts.hasDate());
        assertFalse(parts.hasTime());
    }
}
