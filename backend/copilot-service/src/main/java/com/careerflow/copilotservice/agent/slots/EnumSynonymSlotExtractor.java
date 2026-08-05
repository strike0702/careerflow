package com.careerflow.copilotservice.agent.slots;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Component
public class EnumSynonymSlotExtractor implements DeterministicSlotExtractor {

    private final SlotCatalog slotCatalog;

    public EnumSynonymSlotExtractor(SlotCatalog slotCatalog) {
        this.slotCatalog = slotCatalog;
    }

    @Override
    public Optional<Map<String, Object>> extract(String userMessage, ExtractionContext context) {
        String normalized = userMessage.toLowerCase(Locale.ROOT);
        Map<String, Object> filled = new LinkedHashMap<>();

        for (String missingSlot : context.missingSlots()) {
            slotCatalog.findSpec(context.toolName(), missingSlot).ifPresent(spec -> {
                if (spec.kind() != SlotKind.ENUM) {
                    return;
                }
                for (Map.Entry<String, String> entry : spec.synonyms().entrySet()) {
                    if (normalized.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                        filled.put(spec.name(), entry.getValue());
                        return;
                    }
                }
                for (String enumValue : spec.enumValues()) {
                    if (normalized.contains(enumValue.toLowerCase(Locale.ROOT).replace('_', ' '))) {
                        filled.put(spec.name(), enumValue);
                        return;
                    }
                }
            });
        }

        return filled.isEmpty() ? Optional.empty() : Optional.of(Map.copyOf(filled));
    }
}
