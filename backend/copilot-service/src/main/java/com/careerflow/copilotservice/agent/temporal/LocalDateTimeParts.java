package com.careerflow.copilotservice.agent.temporal;

import java.time.LocalDate;
import java.time.LocalTime;

public record LocalDateTimeParts(LocalDate date, LocalTime time) {

    public boolean hasDate() {
        return date != null;
    }

    public boolean hasTime() {
        return time != null;
    }

    public static LocalDateTimeParts empty() {
        return new LocalDateTimeParts(null, null);
    }
}
