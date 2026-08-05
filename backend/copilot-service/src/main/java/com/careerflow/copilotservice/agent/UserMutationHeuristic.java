package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.llm.LlmToolCall;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

public final class UserMutationHeuristic {

    private static final Pattern MUTATION_VERB = Pattern.compile(
        "\\b(change|move|set|update|mark|switch|promote)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern STATUS_HINT = Pattern.compile(
        "\\b(status|stage|phase|interview|applied|offered|hired|rejected|withdrawn|wishlist|assessment)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern WRITE_INTENT = Pattern.compile(
        "\\b(schedule|book|create|add|delete|remove|set|update|change|mark|record|save|upsert|cancel|reschedule)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern WRITE_DOMAIN = Pattern.compile(
        "\\b(interview|application|resume|offer|status|round|profile|retrospective|primary)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern CLARIFICATION_FOLLOW_UP = Pattern.compile(
        "\\b(technical|behavioral|remote|onsite|phone|phone[_ ]screen|system[_ ]design|hiring[_ ]manager)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern UUID_PATTERN = Pattern.compile(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
    );

    private UserMutationHeuristic() {
    }

    public static boolean impliesStatusMutation(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return false;
        }
        return MUTATION_VERB.matcher(userMessage).find() && STATUS_HINT.matcher(userMessage).find();
    }

    public static boolean impliesWriteIntent(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return false;
        }
        String normalized = userMessage.toLowerCase(Locale.ROOT);
        if (CLARIFICATION_FOLLOW_UP.matcher(normalized).find()) {
            return true;
        }
        return WRITE_INTENT.matcher(normalized).find() && WRITE_DOMAIN.matcher(normalized).find();
    }

    public static boolean impliesCompanyBasedMutation(String userMessage) {
        if (!impliesStatusMutation(userMessage)) {
            return false;
        }
        return !UUID_PATTERN.matcher(userMessage).find();
    }

    public static boolean hasTrustworthyApplicationId(LlmToolCall toolCall) {
        if (toolCall == null || toolCall.argumentsJson() == null || toolCall.argumentsJson().isBlank()) {
            return false;
        }
        String json = toolCall.argumentsJson();
        int keyIndex = json.indexOf("applicationId");
        if (keyIndex < 0) {
            return false;
        }
        int uuidStart = json.indexOf('"', json.indexOf(':', keyIndex) + 1);
        if (uuidStart < 0) {
            return false;
        }
        int uuidEnd = json.indexOf('"', uuidStart + 1);
        if (uuidEnd <= uuidStart) {
            return false;
        }
        String candidate = json.substring(uuidStart + 1, uuidEnd);
        try {
            UUID.fromString(candidate);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
