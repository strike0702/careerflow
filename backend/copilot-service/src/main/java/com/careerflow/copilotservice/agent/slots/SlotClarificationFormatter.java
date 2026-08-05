package com.careerflow.copilotservice.agent.slots;

import java.util.Locale;
import java.util.stream.Collectors;

final class SlotClarificationFormatter {

    private SlotClarificationFormatter() {
    }

    static String formatQuestion(SlotSpec spec) {
        if (spec.kind() != SlotKind.ENUM || spec.enumValues().isEmpty()) {
            return spec.question();
        }
        String stem = spec.question()
            .replaceAll("\\s*\\(for example[^)]*\\)", "")
            .replaceAll("\\s*\\(e\\.g\\.[^)]*\\)", "")
            .trim();
        if (!stem.endsWith("?")) {
            stem = stem + "?";
        }
        String options = spec.enumValues().stream()
            .map(SlotClarificationFormatter::humanizeEnum)
            .collect(Collectors.joining(", "));
        return stem + " Choose one: " + options + ".";
    }

    private static String humanizeEnum(String value) {
        if (value.equals(value.toUpperCase(Locale.ROOT)) && !value.contains("_") && value.length() <= 3) {
            return value;
        }
        String[] parts = value.split("_");
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < parts.length; index++) {
            if (index > 0) {
                builder.append(' ');
            }
            String part = parts[index].toLowerCase(Locale.ROOT);
            if (!part.isEmpty()) {
                builder.append(Character.toUpperCase(part.charAt(0)));
                if (part.length() > 1) {
                    builder.append(part.substring(1));
                }
            }
        }
        return builder.toString();
    }
}
