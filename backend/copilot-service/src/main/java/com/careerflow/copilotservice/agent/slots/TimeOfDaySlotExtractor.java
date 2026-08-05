package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.agent.temporal.TemporalSlotCodec;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TimeOfDaySlotExtractor implements DeterministicSlotExtractor {

    private static final Pattern EXPLICIT_TIME = Pattern.compile(
        "\\b(?:at\\s+)?(\\d{1,2})(?:[:.](\\d{2})|\\s+(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TWENTY_FOUR_HOUR = Pattern.compile("\\b(?:at\\s+)?(\\d{1,2})[:.](\\d{2})\\b");
    private static final Pattern AT_HOUR = Pattern.compile("\\bat\\s+(\\d{1,2})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARE_HOUR_REPLY = Pattern.compile(
        "^\\s*(\\d{1,2})(?:[:.](\\d{2})|\\s+(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?\\s*$",
        Pattern.CASE_INSENSITIVE
    );

    private final SlotCatalog slotCatalog;

    public TimeOfDaySlotExtractor(SlotCatalog slotCatalog) {
        this.slotCatalog = slotCatalog;
    }

    @Override
    public Optional<Map<String, Object>> extract(String userMessage, ExtractionContext context) {
        Optional<TemporalSlotTargets.DateTimeTarget> target =
            TemporalSlotTargets.findDateTimeTarget(context.toolName(), slotCatalog, context.missingSlots());
        if (target.isEmpty() || !target.get().hasTimeSlot()) {
            return Optional.empty();
        }
        if (!context.missingSlots().contains(target.get().timeSlot())) {
            return Optional.empty();
        }

        String normalized = userMessage.toLowerCase(Locale.ROOT).trim();
        if (normalized.contains("noon")) {
            return Optional.of(Map.of(target.get().timeSlot(), TemporalSlotCodec.formatLocalTime(LocalTime.NOON)));
        }
        if (normalized.contains("midnight")) {
            return Optional.of(Map.of(target.get().timeSlot(), TemporalSlotCodec.formatLocalTime(LocalTime.MIDNIGHT)));
        }

        ParsedTime parsed = parseTime(normalized);
        if (parsed == null) {
            return Optional.empty();
        }

        Map<String, Object> filled = new LinkedHashMap<>();
        filled.put(target.get().timeSlot(), TemporalSlotCodec.formatLocalTime(parsed.time()));
        return Optional.of(Map.copyOf(filled));
    }

    private ParsedTime parseTime(String normalized) {
        Matcher explicit = EXPLICIT_TIME.matcher(normalized);
        if (explicit.find()) {
            ParsedTime parsed = toParsedTime(
                Integer.parseInt(explicit.group(1)),
                parseMinuteGroup(explicit.group(2), explicit.group(3)),
                explicit.group(4)
            );
            if (parsed != null) {
                return parsed;
            }
        }

        Matcher twentyFour = TWENTY_FOUR_HOUR.matcher(normalized);
        if (twentyFour.find()) {
            ParsedTime parsed = toParsedTime(
                Integer.parseInt(twentyFour.group(1)),
                Integer.parseInt(twentyFour.group(2)),
                null
            );
            if (parsed != null) {
                return parsed;
            }
        }

        Matcher atHour = AT_HOUR.matcher(normalized);
        if (atHour.find()) {
            ParsedTime parsed = toParsedTime(Integer.parseInt(atHour.group(1)), 0, null);
            if (parsed != null) {
                return parsed;
            }
        }

        Matcher bareReply = BARE_HOUR_REPLY.matcher(normalized);
        if (bareReply.matches()) {
            ParsedTime parsed = toParsedTime(
                Integer.parseInt(bareReply.group(1)),
                parseMinuteGroup(bareReply.group(2), bareReply.group(3)),
                bareReply.group(4)
            );
            if (parsed != null) {
                return parsed;
            }
        }

        return null;
    }

    private static int parseMinuteGroup(String colonOrDotMinute, String spacedMinute) {
        if (colonOrDotMinute != null) {
            return Integer.parseInt(colonOrDotMinute);
        }
        if (spacedMinute != null) {
            return Integer.parseInt(spacedMinute);
        }
        return 0;
    }

    private ParsedTime toParsedTime(int hour, int minute, String amPm) {
        if (amPm != null) {
            String lower = amPm.toLowerCase(Locale.ROOT).replace(".", "");
            if ("pm".equals(lower) && hour < 12) {
                hour += 12;
            } else if ("am".equals(lower) && hour == 12) {
                hour = 0;
            }
        }
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            return null;
        }
        try {
            return new ParsedTime(LocalTime.of(hour, minute));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private record ParsedTime(LocalTime time) {
    }
}
