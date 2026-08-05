package com.careerflow.copilotservice.agent.guard;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class ProseClarificationInterceptor {

    private static final Pattern INTERROGATIVE = Pattern.compile("\\?\\s*$");
    private static final Pattern CLARIFICATION_HINT = Pattern.compile(
        "\\b(let me know|could you|please tell|what time|which|when should|need (?:one|a) detail|"
            + "i(?:'ll| will) need|need from you|once i have|few more details|more details|"
            + "what i need from you|to create the interview|schedule the interview for you)\\b",
        Pattern.CASE_INSENSITIVE
    );

    public boolean isProseClarification(String content) {
        if (content == null || content.isBlank()) {
            return false;
        }
        String trimmed = content.trim();
        if (INTERROGATIVE.matcher(trimmed).find() || CLARIFICATION_HINT.matcher(trimmed).find()) {
            return true;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        return lower.contains("|") && lower.contains("time") && lower.contains("detail");
    }

    public boolean impliesCancel(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return false;
        }
        String normalized = userMessage.toLowerCase(Locale.ROOT).trim();
        return normalized.matches("^(cancel|stop|nevermind|never mind|forget it|abort).*");
    }
}
