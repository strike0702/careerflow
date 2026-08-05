package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.agent.CopilotTurnScope;
import com.careerflow.copilotservice.agent.temporal.TemporalSlotCodec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class RelativeDateSlotExtractor implements DeterministicSlotExtractor {

    private static final Pattern ORDINAL_DAY = Pattern.compile(
        "\\b(?:on\\s+)?(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)(?:\\b|\\s+of\\b)",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern ON_DAY = Pattern.compile(
        "\\bon\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern ISO_DATE = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern MONTH_DAY = Pattern.compile(
        "\\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern DAY_MONTH = Pattern.compile(
        "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern NEXT_WEEKDAY = Pattern.compile(
        "\\bnext\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern THIS_WEEKDAY = Pattern.compile(
        "\\bthis\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PLAIN_WEEKDAY = Pattern.compile(
        "\\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern NOT_BUT_WEEKDAY = Pattern.compile(
        "\\bnot\\s+(?:on\\s+)?(?:the\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b"
            + "(?:[^a-z]{0,40})\\bbut\\s+(?:on\\s+)?(?:the\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INSTEAD_WEEKDAY = Pattern.compile(
        "\\b(?:instead\\s+of|rather\\s+than)\\s+(?:on\\s+)?(?:the\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b"
            + "(?:[^a-z]{0,40})\\b(?:on\\s+)?(?:the\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private final SlotCatalog slotCatalog;
    private final Clock clock;

    @Autowired
    public RelativeDateSlotExtractor(SlotCatalog slotCatalog) {
        this(slotCatalog, Clock.systemUTC());
    }

    RelativeDateSlotExtractor(SlotCatalog slotCatalog, Clock clock) {
        this.slotCatalog = slotCatalog;
        this.clock = clock;
    }

    @Override
    public Optional<Map<String, Object>> extract(String userMessage, ExtractionContext context) {
        String normalized = userMessage.toLowerCase(Locale.ROOT);
        Optional<TemporalSlotTargets.DateTimeTarget> target =
            TemporalSlotTargets.findDateTimeTarget(context.toolName(), slotCatalog, context.missingSlots());
        if (target.isEmpty()) {
            target = TemporalSlotTargets.findAnyDateTimeTarget(context.toolName(), slotCatalog);
        }
        if (target.isEmpty()) {
            return Optional.empty();
        }

        TemporalSlotTargets.DateTimeTarget slots = target.get();
        boolean dateMissing = context.missingSlots().contains(slots.dateSlot());
        if (!dateMissing && !hasExplicitDateCue(normalized)) {
            return Optional.empty();
        }

        ZoneId zone = CopilotTurnScope.userZone();
        LocalDate today = LocalDate.now(clock.withZone(zone));

        ResolvedDate resolved = resolveDate(normalized, today);
        if (resolved == null) {
            return Optional.empty();
        }

        Map<String, Object> filled = new LinkedHashMap<>();
        filled.put(slots.dateSlot(), TemporalSlotCodec.formatLocalDate(resolved.date()));
        filled.put(slots.dateCueSlot(), resolved.cue());
        return Optional.of(Map.copyOf(filled));
    }

    private boolean hasExplicitDateCue(String normalized) {
        if (normalized.contains("day after tomorrow")
            || normalized.contains("tomorrow")
            || normalized.contains("today")) {
            return true;
        }
        return NOT_BUT_WEEKDAY.matcher(normalized).find()
            || INSTEAD_WEEKDAY.matcher(normalized).find()
            || NEXT_WEEKDAY.matcher(normalized).find()
            || THIS_WEEKDAY.matcher(normalized).find()
            || PLAIN_WEEKDAY.matcher(normalized).find()
            || ISO_DATE.matcher(normalized).find()
            || MONTH_DAY.matcher(normalized).find()
            || DAY_MONTH.matcher(normalized).find()
            || ORDINAL_DAY.matcher(normalized).find()
            || ON_DAY.matcher(normalized).find();
    }

    private ResolvedDate resolveDate(String normalized, LocalDate today) {
        if (normalized.contains("day after tomorrow")) {
            return new ResolvedDate(today.plusDays(2), "RELATIVE:DAY_AFTER_TOMORROW");
        }
        if (normalized.contains("tomorrow")) {
            return new ResolvedDate(today.plusDays(1), "RELATIVE:TOMORROW");
        }
        if (normalized.contains("today")) {
            return new ResolvedDate(today, "RELATIVE:TODAY");
        }

        Matcher notBut = NOT_BUT_WEEKDAY.matcher(normalized);
        if (notBut.find()) {
            return resolveWeekday(notBut.group(2), today);
        }

        Matcher instead = INSTEAD_WEEKDAY.matcher(normalized);
        if (instead.find()) {
            return resolveWeekday(instead.group(2), today);
        }

        Matcher nextWeekday = NEXT_WEEKDAY.matcher(normalized);
        if (nextWeekday.find()) {
            DayOfWeek day = DayOfWeek.valueOf(nextWeekday.group(1).toUpperCase(Locale.ROOT));
            return new ResolvedDate(today.with(TemporalAdjusters.next(day)), "WEEKDAY:" + day.name());
        }

        Matcher thisWeekday = THIS_WEEKDAY.matcher(normalized);
        if (thisWeekday.find()) {
            DayOfWeek day = DayOfWeek.valueOf(thisWeekday.group(1).toUpperCase(Locale.ROOT));
            return new ResolvedDate(nextOrSame(today, day), "WEEKDAY:" + day.name());
        }

        Matcher plainWeekday = PLAIN_WEEKDAY.matcher(normalized);
        if (plainWeekday.find()) {
            return resolveWeekday(plainWeekday.group(1), today);
        }

        Matcher iso = ISO_DATE.matcher(normalized);
        if (iso.find()) {
            LocalDate date = LocalDate.parse(iso.group(1));
            return new ResolvedDate(date, "EXPLICIT");
        }

        Matcher monthDay = MONTH_DAY.matcher(normalized);
        if (monthDay.find()) {
            LocalDate date = resolveMonthDay(monthDay.group(1), Integer.parseInt(monthDay.group(2)), today);
            if (date != null) {
                return new ResolvedDate(date, "EXPLICIT");
            }
        }

        Matcher dayMonth = DAY_MONTH.matcher(normalized);
        if (dayMonth.find()) {
            LocalDate date = resolveMonthDay(dayMonth.group(2), Integer.parseInt(dayMonth.group(1)), today);
            if (date != null) {
                return new ResolvedDate(date, "EXPLICIT");
            }
        }

        Matcher ordinal = ORDINAL_DAY.matcher(normalized);
        if (ordinal.find()) {
            int day = Integer.parseInt(ordinal.group(1));
            LocalDate date = resolveDayOfMonth(day, today);
            if (date != null) {
                return new ResolvedDate(date, "DAY_OF_MONTH:" + day);
            }
        }

        Matcher onDay = ON_DAY.matcher(normalized);
        if (onDay.find()) {
            int day = Integer.parseInt(onDay.group(1));
            LocalDate date = resolveDayOfMonth(day, today);
            if (date != null) {
                return new ResolvedDate(date, "DAY_OF_MONTH:" + day);
            }
        }

        return null;
    }

    private ResolvedDate resolveWeekday(String weekdayToken, LocalDate today) {
        DayOfWeek day = DayOfWeek.valueOf(weekdayToken.toUpperCase(Locale.ROOT));
        return new ResolvedDate(nextOrSame(today, day), "WEEKDAY:" + day.name());
    }

    private LocalDate nextOrSame(LocalDate today, DayOfWeek dayOfWeek) {
        if (today.getDayOfWeek() == dayOfWeek) {
            return today;
        }
        return today.with(TemporalAdjusters.next(dayOfWeek));
    }

    private LocalDate resolveDayOfMonth(int day, LocalDate today) {
        if (day < 1 || day > 31) {
            return null;
        }
        LocalDate candidate = safeDate(today.getYear(), today.getMonthValue(), day);
        if (candidate == null) {
            return null;
        }
        if (!candidate.isBefore(today)) {
            return candidate;
        }
        LocalDate nextMonth = safeDate(today.plusMonths(1).getYear(), today.plusMonths(1).getMonthValue(), day);
        return nextMonth != null ? nextMonth : candidate;
    }

    private LocalDate resolveMonthDay(String monthToken, int day, LocalDate today) {
        Month month = parseMonth(monthToken);
        if (month == null || day < 1 || day > 31) {
            return null;
        }
        LocalDate candidate = safeDate(today.getYear(), month.getValue(), day);
        if (candidate == null) {
            return null;
        }
        if (!candidate.isBefore(today)) {
            return candidate;
        }
        return safeDate(today.getYear() + 1, month.getValue(), day);
    }

    private Month parseMonth(String token) {
        String normalized = token.toLowerCase(Locale.ROOT);
        for (Month month : Month.values()) {
            String name = month.name().toLowerCase(Locale.ROOT);
            String shortName = name.substring(0, Math.min(3, name.length()));
            if (normalized.startsWith(shortName) || normalized.startsWith(name)) {
                return month;
            }
        }
        return null;
    }

    private LocalDate safeDate(int year, int month, int day) {
        try {
            return LocalDate.of(year, month, day);
        } catch (Exception ex) {
            return null;
        }
    }

    private record ResolvedDate(LocalDate date, String cue) {
    }
}
