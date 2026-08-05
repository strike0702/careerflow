package com.careerflow.copilotservice.agent.temporal;

import com.careerflow.copilotservice.agent.slots.SlotCatalog;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class TemporalArgumentDecomposer {

    private final SlotCatalog slotCatalog;

    public TemporalArgumentDecomposer(SlotCatalog slotCatalog) {
        this.slotCatalog = slotCatalog;
    }

    public Map<String, Object> decompose(String toolName, Map<String, Object> arguments, ZoneId zone) {
        if (arguments == null || arguments.isEmpty()) {
            return Map.of();
        }
        LinkedHashMap<String, Object> result = new LinkedHashMap<>(arguments);
        for (TemporalSlotBinding binding : slotCatalog.temporalBindings(toolName)) {
            decomposeBinding(result, binding, zone);
        }
        return Map.copyOf(result);
    }

    private void decomposeBinding(LinkedHashMap<String, Object> args, TemporalSlotBinding binding, ZoneId zone) {
        Object composite = args.get(binding.compositeArg());
        if (composite == null) {
            return;
        }
        LocalDateTimeParts parts = TemporalSlotCodec.decompose(composite, zone);
        if (parts.hasDate() && !args.containsKey(binding.dateSlot())) {
            args.put(binding.dateSlot(), TemporalSlotCodec.formatLocalDate(parts.date()));
        }
        if (binding.hasTimeSlot() && parts.hasTime() && !args.containsKey(binding.timeSlot())) {
            args.put(binding.timeSlot(), TemporalSlotCodec.formatLocalTime(parts.time()));
        }
        args.remove(binding.compositeArg());
    }
}
