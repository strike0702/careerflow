package com.careerflow.copilotservice.stt.service;

import com.careerflow.copilotservice.llm.CopilotLlmException;
import com.careerflow.copilotservice.llm.LlmFailureMapper;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GroqTranscriptionClientTest {

    private MockRestServiceServer server;
    private GroqTranscriptionClient client;

    @BeforeEach
    void setUp() {
        CopilotProperties properties = new CopilotProperties();
        properties.getStt().setModel("whisper-large-v3-turbo");
        properties.getStt().setLanguage("en");

        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.baseUrl("http://localhost").build();

        client = new GroqTranscriptionClient(
            restClient,
            properties,
            new SttPromptBuilder(properties),
            new LlmFailureMapper(properties)
        );
    }

    @Test
    void sendsMp4FilenameForAudioMp4() {
        server.expect(requestTo("http://localhost/v1/audio/transcriptions"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(request -> {
                String body = request.getBody().toString();
                assertTrue(body.contains("filename=\"audio.mp4\""));
                assertTrue(body.contains("whisper-large-v3-turbo"));
                assertTrue(body.contains("temperature"));
            })
            .andRespond(withSuccess("{\"text\":\"Move Stripe to interview\"}", MediaType.APPLICATION_JSON));

        String transcript = client.transcribe(new byte[] { 1, 2, 3 }, "audio/mp4");

        assertEquals("Move Stripe to interview", transcript);
        server.verify();
    }

    @Test
    void mapsUnauthorizedToProviderAuth() {
        server.expect(requestTo("http://localhost/v1/audio/transcriptions"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        CopilotLlmException ex = assertThrows(
            CopilotLlmException.class,
            () -> client.transcribe(new byte[] { 1 }, "audio/webm")
        );

        assertEquals(CopilotLlmException.Category.PROVIDER_AUTH, ex.category());
    }

    @Test
    void mapsRateLimitToProviderRateLimit() {
        server.expect(requestTo("http://localhost/v1/audio/transcriptions"))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        CopilotLlmException ex = assertThrows(
            CopilotLlmException.class,
            () -> client.transcribe(new byte[] { 1 }, "audio/webm")
        );

        assertEquals(CopilotLlmException.Category.PROVIDER_RATE_LIMIT, ex.category());
    }
}
