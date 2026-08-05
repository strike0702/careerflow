package com.careerflow.copilotservice.agent.temporal;

import com.careerflow.copilotservice.agent.slots.SlotCatalog;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class TemporalArgumentComposer {

    private final SlotCatalog slotCatalog;
    private final TemporalSanityGuard sanityGuard;

    public TemporalArgumentComposer(SlotCatalog slotCatalog, TemporalSanityGuard sanityGuard) {
        this.slotCatalog = slotCatalog;
        this.sanityGuard = sanityGuard;
    }

    public Map<String, Object> composeForExecution(String toolName, Map<String, Object> arguments, ZoneId zone) {
        return compose(toolName, arguments, zone, true);
    }

    public Map<String, Object> composeForDisplay(String toolName, Map<String, Object> arguments, ZoneId zone) {
        return compose(toolName, arguments, zone, false);
    }

    private Map<String, Object> compose(String toolName, Map<String, Object> arguments, ZoneId zone, boolean execution) {
        LinkedHashMap<String, Object> result = new LinkedHashMap<>(arguments == null ? Map.of() : arguments);
        for (TemporalSlotBinding binding : slotCatalog.temporalBindings(toolName)) {
            composeBinding(toolName, result, binding, zone, execution);
        }
        stripInternalCueKeys(result);
        return Map.copyOf(result);
    }

    private void composeBinding(
        String toolName,
        LinkedHashMap<String, Object> args,
        TemporalSlotBinding binding,
        ZoneId zone,
        boolean execution
    ) {
        LocalDate date = TemporalSlotCodec.parseLocalDate(args.get(binding.dateSlot()));
        if (!binding.hasTimeSlot()) {
            if (date != null) {
                args.put(binding.compositeArg(), TemporalSlotCodec.formatLocalDate(date));
            }
            args.remove(binding.dateSlot());
            removeCue(args, binding);
            return;
        }

        LocalTime time = TemporalSlotCodec.parseLocalTime(args.get(binding.timeSlot()));
        if (date == null || time == null) {
            args.remove(binding.dateSlot());
            args.remove(binding.timeSlot());
            removeCue(args, binding);
            return;
        }

        String cue = args.get(binding.dateCueSlot()) == null
            ? null
            : String.valueOf(args.get(binding.dateCueSlot()));
        LocalDate adjustedDate = sanityGuard.adjustPastDate(toolName, date, time, cue, zone);
        LocalTime adjustedTime = time;
        if (execution && adjustedDate != null && !adjustedDate.equals(date)) {
            date = adjustedDate;
        }

        if (execution) {
            Instant instant = TemporalSlotCodec.compose(date, time, zone);
            args.put(binding.compositeArg(), instant.toString());
        } else {
            args.put(binding.compositeArg(), TemporalSlotCodec.formatDisplay(date, time));
        }
        args.remove(binding.dateSlot());
        args.remove(binding.timeSlot());
        removeCue(args, binding);
    }

    private static void removeCue(LinkedHashMap<String, Object> args, TemporalSlotBinding binding) {
        if (binding.dateCueSlot() != null) {
            args.remove(binding.dateCueSlot());
        }
    }

    private static void stripInternalCueKeys(LinkedHashMap<String, Object> args) {
        args.keySet().removeIf(key -> key.startsWith("_") && key.endsWith("Cue"));
    }
}
