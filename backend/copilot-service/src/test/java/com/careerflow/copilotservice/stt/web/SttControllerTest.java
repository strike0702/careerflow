package com.careerflow.copilotservice.stt.web;

import com.careerflow.copilotservice.AbstractIntegrationTest;
import com.careerflow.copilotservice.shared.guardrails.RateLimiter;
import com.careerflow.copilotservice.stt.service.GroqTranscriptionClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class SttControllerTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private GroqTranscriptionClient groqTranscriptionClient;

    @SpyBean
    private RateLimiter rateLimiter;

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(multipart("/api/v1/copilot/stt")
                .file(new MockMultipartFile("audio", "clip.webm", "audio/webm", new byte[] { 1, 2, 3 })))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsEmptyAudio() throws Exception {
        mockMvc.perform(multipart("/api/v1/copilot/stt")
                .file(new MockMultipartFile("audio", "clip.webm", "audio/webm", new byte[0]))
                .header("Authorization", "Bearer user-a"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.category").value("VALIDATION"));
    }

    @Test
    void rejectsNonAudioContentType() throws Exception {
        mockMvc.perform(multipart("/api/v1/copilot/stt")
                .file(new MockMultipartFile("audio", "clip.txt", "text/plain", "hello".getBytes()))
                .header("Authorization", "Bearer user-a"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.category").value("VALIDATION"));
    }

    @Test
    void transcribesAudioSuccessfully() throws Exception {
        when(groqTranscriptionClient.transcribe(any(byte[].class), anyString()))
            .thenReturn("Show my applications");

        mockMvc.perform(multipart("/api/v1/copilot/stt")
                .file(new MockMultipartFile("audio", "clip.webm", "audio/webm", new byte[] { 1, 2, 3, 4 }))
                .header("Authorization", "Bearer user-a"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.text").value("Show my applications"))
            .andExpect(jsonPath("$.durationMs").isNumber());
    }

    @Test
    void returnsValidationWhenRateLimited() throws Exception {
        doThrow(new IllegalArgumentException("Rate limit exceeded. Please wait before sending more messages."))
            .when(rateLimiter)
            .checkAllowed(eq("rate-limit-user"));

        mockMvc.perform(multipart("/api/v1/copilot/stt")
                .file(new MockMultipartFile("audio", "clip.webm", "audio/webm", new byte[] { 9 }))
                .header("Authorization", "Bearer rate-limit-user"))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.category").value("PROVIDER_RATE_LIMIT"));
    }
}
