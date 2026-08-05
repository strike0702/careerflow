package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.agent.CopilotTurnScope;
import com.careerflow.copilotservice.tools.ToolRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeterministicSlotExtractorTest {

    private final SlotCatalog slotCatalog = new SlotCatalog(new ToolRegistry());

    @AfterEach
    void tearDown() {
        CopilotTurnScope.end();
    }

    @Test
    void bareTimeReplyFillsScheduledTime() {
        CopilotTurnScope.begin("Asia/Kolkata");
        TimeOfDaySlotExtractor extractor = new TimeOfDaySlotExtractor(slotCatalog);

        var result = extractor.extract(
            "its at 3pm",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("scheduledTime"),
                Map.of("scheduledDate", "2026-08-07")
            )
        );

        assertTrue(result.isPresent());
        assertEquals("15:00:00", result.get().get("scheduledTime"));
    }

    @Test
    void fridayFillsRelativeDate() {
        CopilotTurnScope.begin("UTC");
        Clock wednesday = Clock.fixed(Instant.parse("2026-08-05T12:00:00Z"), ZoneId.of("UTC"));
        RelativeDateSlotExtractor extractor = new RelativeDateSlotExtractor(slotCatalog, wednesday);

        var result = extractor.extract(
            "friday",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("scheduledDate"),
                Map.of()
            )
        );

        assertTrue(result.isPresent());
        assertEquals("2026-08-07", result.get().get("scheduledDate"));
    }

    @Test
    void dayOfMonthAndTimeInSameMessageFillSplitSlots() {
        CopilotTurnScope.begin("Asia/Kolkata");
        Clock wednesday = Clock.fixed(Instant.parse("2026-08-05T06:30:00Z"), ZoneId.of("Asia/Kolkata"));
        RelativeDateSlotExtractor dateExtractor = new RelativeDateSlotExtractor(slotCatalog, wednesday);
        TimeOfDaySlotExtractor timeExtractor = new TimeOfDaySlotExtractor(slotCatalog);

        var date = dateExtractor.extract(
            "schedule it on 7th at 5pm",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("scheduledDate", "scheduledTime"),
                Map.of()
            )
        );
        assertTrue(date.isPresent());
        assertEquals("2026-08-07", date.get().get("scheduledDate"));

        var working = new LinkedHashMap<>(date.get());
        var time = timeExtractor.extract(
            "schedule it on 7th at 5pm",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("scheduledTime"),
                working
            )
        );

        assertTrue(time.isPresent());
        assertEquals("17:00:00", time.get().get("scheduledTime"));
    }

    @Test
    void scheduleTwoRoundsDoesNotSetDate() {
        CopilotTurnScope.begin("UTC");
        RelativeDateSlotExtractor extractor = new RelativeDateSlotExtractor(slotCatalog);

        var result = extractor.extract(
            "schedule 2 rounds",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("scheduledDate"),
                Map.of()
            )
        );

        assertFalse(result.isPresent());
    }

    @Test
    void spacedAndDottedTimesFillScheduledTime() {
        CopilotTurnScope.begin("Asia/Kolkata");
        TimeOfDaySlotExtractor extractor = new TimeOfDaySlotExtractor(slotCatalog);
        var context = new DeterministicSlotExtractor.ExtractionContext(
            "schedule_interview",
            List.of("scheduledTime"),
            Map.of("scheduledDate", "2026-08-07")
        );

        assertEquals(
            "19:30:00",
            extractor.extract("7:30 pm", context).orElseThrow().get("scheduledTime")
        );
        assertEquals(
            "19:30:00",
            extractor.extract("7 30 pm", context).orElseThrow().get("scheduledTime")
        );
        assertEquals(
            "19:30:00",
            extractor.extract("7.30 pm", context).orElseThrow().get("scheduledTime")
        );
        assertEquals(
            "07:30:00",
            extractor.extract("7:30", context).orElseThrow().get("scheduledTime")
        );
    }

    @Test
    void jobTitleWithNumberDoesNotSetTime() {
        CopilotTurnScope.begin("UTC");
        TimeOfDaySlotExtractor extractor = new TimeOfDaySlotExtractor(slotCatalog);

        var result = extractor.extract(
            "Software Engineer 1 at Groww",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("scheduledTime"),
                Map.of("scheduledDate", "2026-08-07")
            )
        );

        assertFalse(result.isPresent());
    }

    @Test
    void notFridayButSaturdayOverwritesExistingDate() {
        CopilotTurnScope.begin("Asia/Kolkata");
        Clock wednesday = Clock.fixed(Instant.parse("2026-08-05T06:30:00Z"), ZoneId.of("Asia/Kolkata"));
        RelativeDateSlotExtractor extractor = new RelativeDateSlotExtractor(slotCatalog, wednesday);

        var result = extractor.extract(
            "it's technical round in remote mode, schedule it at 7pm... also not on friday but saturday",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("roundType", "mode", "scheduledTime"),
                Map.of("scheduledDate", "2026-08-07", "_scheduledDateCue", "WEEKDAY:FRIDAY")
            )
        );

        assertTrue(result.isPresent());
        assertEquals("2026-08-08", result.get().get("scheduledDate"));
        assertEquals("WEEKDAY:SATURDAY", result.get().get("_scheduledDateCue"));
    }

    @Test
    void saturdayMentionOverwritesExistingFridayWhenDateAlreadyFilled() {
        CopilotTurnScope.begin("Asia/Kolkata");
        Clock wednesday = Clock.fixed(Instant.parse("2026-08-05T06:30:00Z"), ZoneId.of("Asia/Kolkata"));
        RelativeDateSlotExtractor extractor = new RelativeDateSlotExtractor(slotCatalog, wednesday);

        var result = extractor.extract(
            "technical remote saturday at 7pm",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("roundType", "mode", "scheduledTime"),
                Map.of("scheduledDate", "2026-08-07")
            )
        );

        assertTrue(result.isPresent());
        assertEquals("2026-08-08", result.get().get("scheduledDate"));
    }
}
