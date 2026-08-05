package com.careerflow.copilotservice.tools;

import com.careerflow.copilotservice.shared.constants.CopilotToolNames;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ApplicationStatusNormalizer {

    private static final Set<String> VALID_STATUSES = Set.of(
        "WISHLIST",
        "APPLIED",
        "ASSESSMENT",
        "INTERVIEW",
        "OFFERED",
        "HIRED",
        "REJECTED",
        "WITHDRAWN"
    );

    private static final Map<String, String> ALIASES = Map.ofEntries(
        Map.entry("wishlist", "WISHLIST"),
        Map.entry("wish list", "WISHLIST"),
        Map.entry("applied", "APPLIED"),
        Map.entry("assessment", "ASSESSMENT"),
        Map.entry("interview", "INTERVIEW"),
        Map.entry("interviews", "INTERVIEW"),
        Map.entry("interviewing", "INTERVIEW"),
        Map.entry("in interview", "INTERVIEW"),
        Map.entry("interview stage", "INTERVIEW"),
        Map.entry("offered", "OFFERED"),
        Map.entry("offer", "OFFERED"),
        Map.entry("hired", "HIRED"),
        Map.entry("rejected", "REJECTED"),
        Map.entry("withdrawn", "WITHDRAWN")
    );

    private ApplicationStatusNormalizer() {
    }

    public static Map<String, Object> normalizeArguments(String toolName, Map<String, Object> arguments) {
        if (arguments == null || arguments.isEmpty()) {
            return Map.of();
        }
        if (!hasStatusField(toolName)) {
            return arguments;
        }

        Map<String, Object> normalized = new HashMap<>(arguments);
        Object rawStatus = arguments.get("status");
        if (rawStatus != null) {
            normalized.put("status", normalizeStatus(String.valueOf(rawStatus)));
        }
        return normalized;
    }

    public static String normalizeStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return rawStatus;
        }

        String trimmed = rawStatus.trim();
        String upper = trimmed.toUpperCase(Locale.ROOT);
        if (VALID_STATUSES.contains(upper)) {
            return upper;
        }
        if ("INTERVIEWING".equals(upper)) {
            return "INTERVIEW";
        }

        String alias = ALIASES.get(trimmed.toLowerCase(Locale.ROOT));
        if (alias != null) {
            return alias;
        }

        return upper;
    }

    private static boolean hasStatusField(String toolName) {
        return CopilotToolNames.UPDATE_APPLICATION_STATUS.equals(toolName)
            || CopilotToolNames.CREATE_APPLICATION.equals(toolName);
    }
}
