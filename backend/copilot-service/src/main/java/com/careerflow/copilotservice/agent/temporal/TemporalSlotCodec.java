package com.careerflow.copilotservice.agent.temporal;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;

public final class TemporalSlotCodec {

    private static final DateTimeFormatter LOCAL_DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter LOCAL_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter LOCAL_DATE_TIME = new DateTimeFormatterBuilder()
        .append(LOCAL_DATE)
        .appendLiteral('T')
        .appendValue(ChronoField.HOUR_OF_DAY, 1, 2, java.time.format.SignStyle.NOT_NEGATIVE)
        .appendLiteral(':')
        .appendValue(ChronoField.MINUTE_OF_HOUR, 2)
        .optionalStart()
        .appendLiteral(':')
        .appendValue(ChronoField.SECOND_OF_MINUTE, 2)
        .optionalEnd()
        .toFormatter();
    private static final DateTimeFormatter DISPLAY_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private TemporalSlotCodec() {
    }

    public static LocalDateTimeParts decompose(Object raw, ZoneId zone) {
        if (raw == null) {
            return LocalDateTimeParts.empty();
        }
        String text = String.valueOf(raw).trim();
        if (text.isBlank()) {
            return LocalDateTimeParts.empty();
        }

        ZoneId effectiveZone = zone == null ? ZoneOffset.UTC : zone;

        if (hasExplicitOffset(text) || text.endsWith("Z") || text.endsWith("z")) {
            Instant instant = Instant.parse(ensureInstant(text));
            LocalDateTime local = LocalDateTime.ofInstant(instant, effectiveZone);
            return new LocalDateTimeParts(local.toLocalDate(), local.toLocalTime());
        }

        if (text.contains("T")) {
            LocalDateTime localDateTime = LocalDateTime.parse(text, LOCAL_DATE_TIME);
            return new LocalDateTimeParts(localDateTime.toLocalDate(), localDateTime.toLocalTime());
        }

        try {
            LocalDate date = LocalDate.parse(text, LOCAL_DATE);
            return new LocalDateTimeParts(date, null);
        } catch (DateTimeException ex) {
            return LocalDateTimeParts.empty();
        }
    }

    public static Instant compose(LocalDate date, LocalTime time, ZoneId zone) {
        if (date == null || time == null) {
            throw new IllegalArgumentException("Both date and time are required to compose an instant");
        }
        ZoneId effectiveZone = zone == null ? ZoneOffset.UTC : zone;
        return date.atTime(time).atZone(effectiveZone).toInstant();
    }

    public static String formatLocalDate(LocalDate date) {
        return date == null ? null : LOCAL_DATE.format(date);
    }

    public static String formatLocalTime(LocalTime time) {
        return time == null ? null : LOCAL_TIME.format(time);
    }

    public static LocalDate parseLocalDate(Object raw) {
        if (raw == null) {
            return null;
        }
        String text = String.valueOf(raw).trim();
        if (text.isBlank()) {
            return null;
        }
        return LocalDate.parse(text, LOCAL_DATE);
    }

    public static LocalTime parseLocalTime(Object raw) {
        if (raw == null) {
            return null;
        }
        String text = String.valueOf(raw).trim();
        if (text.isBlank()) {
            return null;
        }
        if (!text.contains(":")) {
            text = text + ":00";
        }
        if (text.chars().filter(ch -> ch == ':').count() == 1) {
            text = text + ":00";
        }
        return LocalTime.parse(text, LOCAL_TIME);
    }

    public static String formatDisplay(LocalDate date, LocalTime time) {
        return DISPLAY_DATE_TIME.format(LocalDateTime.of(date, time));
    }

    private static boolean hasExplicitOffset(String raw) {
        return raw.matches(".*[+-]\\d{2}:\\d{2}$") || raw.matches(".*[+-]\\d{4}$");
    }

    private static String ensureInstant(String raw) {
        if (raw.endsWith("Z") || raw.endsWith("z") || hasExplicitOffset(raw)) {
            return raw;
        }
        return raw + "Z";
    }
}
