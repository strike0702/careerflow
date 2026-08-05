package com.careerflow.copilotservice.stt.service;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.springframework.stereotype.Component;

@Component
public class SttPromptBuilder {

    private static final int MAX_PROMPT_CHARS = 900;

    private static final String DEFAULT_PROMPT = """
        CareerFlow job search assistant. Application statuses: WISHLIST, APPLIED, ASSESSMENT, \
        INTERVIEW, OFFERED, HIRED, REJECTED, WITHDRAWN. Sources: LinkedIn, Referral, Indeed, \
        Naukri, Wellfound, Instahyre. Terms: resume, cover letter, recruiter screen, phone screen, \
        onsite, take-home, offer, CTC, notice period, follow-up, dashboard, interview round.
        """.trim();

    private final CopilotProperties properties;

    public SttPromptBuilder(CopilotProperties properties) {
        this.properties = properties;
    }

    public String buildPrompt() {
        String configured = properties.getStt().getPrompt();
        if (configured == null || configured.isBlank()) {
            return truncate(DEFAULT_PROMPT);
        }
        return truncate(configured.trim());
    }

    private static String truncate(String prompt) {
        if (prompt.length() <= MAX_PROMPT_CHARS) {
            return prompt;
        }
        return prompt.substring(0, MAX_PROMPT_CHARS);
    }
}
