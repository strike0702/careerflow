package com.careerflow.copilotservice.agent.slots;

import java.util.List;
import java.util.Map;

public record SlotSpec(
    String name,
    SlotKind kind,
    boolean requiredForExecution,
    String resolverTool,
    List<String> enumValues,
    Map<String, String> synonyms,
    String question
) {
    public SlotSpec {
        enumValues = List.copyOf(enumValues == null ? List.of() : enumValues);
        synonyms = Map.copyOf(synonyms == null ? Map.of() : synonyms);
    }

    public static SlotSpec of(
        String name,
        SlotKind kind,
        boolean required,
        String question
    ) {
        return new SlotSpec(name, kind, required, null, List.of(), Map.of(), question);
    }

    public static SlotSpec uuidRef(String name, String resolverTool, String question) {
        return new SlotSpec(name, SlotKind.UUID_REF, true, resolverTool, List.of(), Map.of(), question);
    }

    public static SlotSpec enumSlot(
        String name,
        List<String> values,
        Map<String, String> synonyms,
        String question
    ) {
        return new SlotSpec(name, SlotKind.ENUM, true, null, values, synonyms, question);
    }
}
