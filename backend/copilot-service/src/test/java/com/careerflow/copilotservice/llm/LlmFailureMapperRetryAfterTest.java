package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LlmFailureMapperRetryAfterTest {

    @Test
    void extractsRetryAfterFromRestClientResponse() {
        CopilotProperties properties = new CopilotProperties();
        LlmFailureMapper mapper = new LlmFailureMapper(properties);

        HttpHeaders headers = new HttpHeaders();
        headers.add("Retry-After", "12");
        RestClientResponseException ex = new RestClientResponseException(
            "rate limit",
            429,
            "Too Many Requests",
            headers,
            new byte[0],
            StandardCharsets.UTF_8
        );

        assertEquals(12, mapper.extractRetryAfter(ex).toSeconds());
    }
}
