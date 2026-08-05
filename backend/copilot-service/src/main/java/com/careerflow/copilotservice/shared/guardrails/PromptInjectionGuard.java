package com.careerflow.copilotservice.shared.guardrails;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

@Component
public class PromptInjectionGuard {

    private static final Logger log = LoggerFactory.getLogger(PromptInjectionGuard.class);

    private static final List<Pattern> SUSPICIOUS_PATTERNS = List.of(
        Pattern.compile("ignore\\s+(all\\s+)?previous\\s+instructions", Pattern.CASE_INSENSITIVE),
        Pattern.compile("disregard\\s+(all\\s+)?(prior|previous)\\s+(rules|instructions)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("reveal\\s+(the\\s+)?system\\s+prompt", Pattern.CASE_INSENSITIVE),
        Pattern.compile("you\\s+are\\s+now\\s+", Pattern.CASE_INSENSITIVE)
    );

    public void inspect(String message) {
        if (message == null || message.isBlank()) {
            return;
        }
        for (Pattern pattern : SUSPICIOUS_PATTERNS) {
            if (pattern.matcher(message).find()) {
                log.warn("Potential prompt injection pattern detected");
                return;
            }
        }
    }
}
