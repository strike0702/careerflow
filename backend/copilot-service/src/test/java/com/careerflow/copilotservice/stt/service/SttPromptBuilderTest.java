package com.careerflow.copilotservice.stt.service;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SttPromptBuilderTest {

    @Test
    void defaultPromptStaysUnderLengthCap() {
        SttPromptBuilder builder = new SttPromptBuilder(new CopilotProperties());

        String prompt = builder.buildPrompt();

        assertTrue(prompt.length() <= 900);
        assertTrue(prompt.contains("CareerFlow"));
        assertTrue(prompt.contains("WISHLIST"));
    }

    @Test
    void configuredPromptIsTruncated() {
        CopilotProperties properties = new CopilotProperties();
        properties.getStt().setPrompt("x".repeat(1200));

        SttPromptBuilder builder = new SttPromptBuilder(properties);

        assertEquals(900, builder.buildPrompt().length());
    }
}
