package com.careerflow.copilotservice.agent.temporal;

import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

@Component
public class TemporalSanityGuard {

    private final Clock clock;

    public TemporalSanityGuard() {
        this(Clock.systemUTC());
    }

    public TemporalSanityGuard(Clock clock) {
        this.clock = clock;
    }

    public LocalDate adjustPastDate(
        String toolName,
        LocalDate date,
        LocalTime time,
        String cue,
        ZoneId zone
    ) {
        if (!isSchedulingTool(toolName) || date == null || time == null) {
            return date;
        }
        ZoneId effectiveZone = zone == null ? ZoneId.of("UTC") : zone;
        LocalDateTime candidate = date.atTime(time);
        LocalDateTime now = LocalDateTime.now(clock.withZone(effectiveZone));
        if (!candidate.isBefore(now)) {
            return date;
        }
        if (cue == null || cue.isBlank()) {
            return date;
        }
        return rollForward(date, cue, now.toLocalDate());
    }

    private LocalDate rollForward(LocalDate date, String cue, LocalDate today) {
        if (cue.startsWith("WEEKDAY:")) {
            DayOfWeek dayOfWeek = DayOfWeek.valueOf(cue.substring("WEEKDAY:".length()));
            LocalDate next = today.with(TemporalAdjusters.next(dayOfWeek));
            return next.isBefore(today) ? next.plusWeeks(1) : next;
        }
        if (cue.startsWith("DAY_OF_MONTH:")) {
            int day = Integer.parseInt(cue.substring("DAY_OF_MONTH:".length()));
            LocalDate nextMonth = safeDate(today.plusMonths(1).getYear(), today.plusMonths(1).getMonthValue(), day);
            if (nextMonth != null && !nextMonth.isBefore(today)) {
                return nextMonth;
            }
            return safeDate(today.getYear(), today.getMonthValue(), day);
        }
        if ("EXPLICIT".equals(cue) || cue.startsWith("RELATIVE:")) {
            return date.plusDays(7);
        }
        return date.plusDays(7);
    }

    private LocalDate safeDate(int year, int month, int day) {
        try {
            return LocalDate.of(year, month, day);
        } catch (Exception ex) {
            return null;
        }
    }

    private static boolean isSchedulingTool(String toolName) {
        return CopilotToolNames.SCHEDULE_INTERVIEW.equals(toolName)
            || CopilotToolNames.UPDATE_INTERVIEW.equals(toolName);
    }
}
