package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.agent.slots.SlotCatalog;
import com.careerflow.copilotservice.agent.slots.SlotKind;
import com.careerflow.copilotservice.agent.slots.SlotSpec;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentComposer;
import com.careerflow.copilotservice.agent.temporal.TemporalSlotBinding;
import com.careerflow.copilotservice.tools.ToolArgumentValidator;
import com.careerflow.copilotservice.tools.ToolDefinition;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class ClarificationGate {

    public static final int MAX_ROUNDS = 2;

    private final ToolArgumentValidator argumentValidator;
    private final SlotCatalog slotCatalog;
    private final TemporalArgumentComposer temporalArgumentComposer;

    public ClarificationGate(
        ToolArgumentValidator argumentValidator,
        SlotCatalog slotCatalog,
        TemporalArgumentComposer temporalArgumentComposer
    ) {
        this.argumentValidator = argumentValidator;
        this.slotCatalog = slotCatalog;
        this.temporalArgumentComposer = temporalArgumentComposer;
    }

    public ClarificationResult evaluate(String toolName, ToolDefinition definition, Map<String, Object> arguments) {
        return evaluate(toolName, definition, arguments, ZoneId.of("UTC"));
    }

    public ClarificationResult evaluate(
        String toolName,
        ToolDefinition definition,
        Map<String, Object> arguments,
        ZoneId zone
    ) {
        Set<String> missing = new LinkedHashSet<>(missingCatalogSlots(toolName, arguments));
        Map<String, Object> executionPreview = temporalArgumentComposer.composeForExecution(
            toolName,
            arguments == null ? Map.of() : arguments,
            zone
        );
        missing.addAll(argumentValidator.collectMissingRequired(definition, executionPreview));
        slotCatalog.temporalBindings(toolName).forEach(binding -> missing.remove(binding.compositeArg()));

        if (missing.isEmpty()) {
            return ClarificationResult.complete();
        }
        return ClarificationResult.needsClarification(List.copyOf(missing));
    }

    private List<String> missingCatalogSlots(String toolName, Map<String, Object> arguments) {
        Map<String, Object> args = arguments == null ? Map.of() : arguments;
        return slotCatalog.specsFor(toolName).stream()
            .filter(spec -> isMissing(toolName, spec, args))
            .map(SlotSpec::name)
            .toList();
    }

    private boolean isMissing(String toolName, SlotSpec spec, Map<String, Object> arguments) {
        if (spec.requiredForExecution()) {
            return isBlank(arguments.get(spec.name()));
        }
        if (spec.kind() == SlotKind.DATE || spec.kind() == SlotKind.TIME) {
            if (hasTemporalPartial(toolName, spec.name(), arguments)) {
                return isBlank(arguments.get(spec.name()));
            }
        }
        return false;
    }

    private boolean hasTemporalPartial(String toolName, String slotName, Map<String, Object> arguments) {
        for (TemporalSlotBinding binding : slotCatalog.temporalBindings(toolName)) {
            if (!binding.hasTimeSlot()) {
                continue;
            }
            if (binding.dateSlot().equals(slotName) || binding.timeSlot().equals(slotName)) {
                boolean hasDate = !isBlank(arguments.get(binding.dateSlot()));
                boolean hasTime = !isBlank(arguments.get(binding.timeSlot()));
                return hasDate || hasTime;
            }
        }
        return false;
    }

    private static boolean isBlank(Object value) {
        if (value == null) {
            return true;
        }
        return String.valueOf(value).trim().isEmpty();
    }

    public Map<String, Object> mergeArgs(Map<String, Object> partialArgs, Map<String, Object> newArgs) {
        java.util.LinkedHashMap<String, Object> merged = new java.util.LinkedHashMap<>();
        if (partialArgs != null) {
            merged.putAll(partialArgs);
        }
        if (newArgs != null) {
            for (Map.Entry<String, Object> entry : newArgs.entrySet()) {
                if (entry.getValue() != null) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return Map.copyOf(merged);
    }

    public static final class ClarificationResult {
        private final boolean complete;
        private final List<String> missingSlots;

        private ClarificationResult(boolean complete, List<String> missingSlots) {
            this.complete = complete;
            this.missingSlots = List.copyOf(missingSlots);
        }

        public static ClarificationResult complete() {
            return new ClarificationResult(true, List.of());
        }

        public static ClarificationResult needsClarification(List<String> missingSlots) {
            return new ClarificationResult(false, missingSlots);
        }

        public boolean needsClarification() {
            return !complete;
        }

        public List<String> missingSlots() {
            return missingSlots;
        }
    }
}
