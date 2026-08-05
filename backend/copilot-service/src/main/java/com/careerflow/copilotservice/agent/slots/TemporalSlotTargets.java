package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.agent.temporal.TemporalSlotBinding;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

final class TemporalSlotTargets {

    private TemporalSlotTargets() {
    }

    static Optional<DateTimeTarget> findDateTimeTarget(String toolName, SlotCatalog catalog, java.util.List<String> missingSlots) {
        for (TemporalSlotBinding binding : catalog.temporalBindings(toolName)) {
            if (!binding.hasTimeSlot()) {
                continue;
            }
            boolean dateMissing = missingSlots.contains(binding.dateSlot());
            boolean timeMissing = missingSlots.contains(binding.timeSlot());
            if (dateMissing || timeMissing) {
                return Optional.of(new DateTimeTarget(binding.dateSlot(), binding.timeSlot(), binding.dateCueSlot()));
            }
        }
        for (SlotSpec spec : catalog.specsFor(toolName)) {
            if (spec.kind() == SlotKind.DATE && missingSlots.contains(spec.name())) {
                return Optional.of(new DateTimeTarget(spec.name(), null, TemporalSlotBinding.dateCueKey(spec.name())));
            }
        }
        return Optional.empty();
    }

    static Optional<DateTimeTarget> findAnyDateTimeTarget(String toolName, SlotCatalog catalog) {
        for (TemporalSlotBinding binding : catalog.temporalBindings(toolName)) {
            if (binding.hasTimeSlot()) {
                return Optional.of(new DateTimeTarget(binding.dateSlot(), binding.timeSlot(), binding.dateCueSlot()));
            }
        }
        for (SlotSpec spec : catalog.specsFor(toolName)) {
            if (spec.kind() == SlotKind.DATE) {
                return Optional.of(new DateTimeTarget(spec.name(), null, TemporalSlotBinding.dateCueKey(spec.name())));
            }
        }
        return Optional.empty();
    }

    static Set<String> temporalSlotNames(String toolName, SlotCatalog catalog) {
        Set<String> names = new LinkedHashSet<>();
        for (TemporalSlotBinding binding : catalog.temporalBindings(toolName)) {
            names.add(binding.dateSlot());
            if (binding.hasTimeSlot()) {
                names.add(binding.timeSlot());
            }
            if (binding.dateCueSlot() != null) {
                names.add(binding.dateCueSlot());
            }
        }
        return Set.copyOf(names);
    }

    record DateTimeTarget(String dateSlot, String timeSlot, String dateCueSlot) {
        boolean hasTimeSlot() {
            return timeSlot != null && !timeSlot.isBlank();
        }
    }
}
