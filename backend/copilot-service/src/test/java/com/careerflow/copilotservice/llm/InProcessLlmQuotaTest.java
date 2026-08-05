package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InProcessLlmQuotaTest {

    @Test
    void allowsConfiguredRequestsPerMinute() {
        CopilotProperties.QuotaProperties quota = new CopilotProperties.QuotaProperties();
        quota.setRequestsPerMinute(2);
        quota.setMaxWait(Duration.ofMillis(100));
        InProcessLlmQuota llmQuota = new InProcessLlmQuota(quota);

        assertDoesNotThrow(llmQuota::acquire);
        assertDoesNotThrow(llmQuota::acquire);
        assertThrows(CopilotLlmException.class, llmQuota::acquire);
    }
}
