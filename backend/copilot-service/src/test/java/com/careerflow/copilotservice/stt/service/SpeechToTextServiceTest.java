package com.careerflow.copilotservice.stt.service;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SpeechToTextServiceTest {

    private SpeechToTextService service;

    @BeforeEach
    void setUp() {
        CopilotProperties properties = new CopilotProperties();
        GroqTranscriptionClient client = mock(GroqTranscriptionClient.class);
        service = new SpeechToTextService(properties, client);
    }

    @Test
    void filtersKnownHallucinations() {
        GroqTranscriptionClient client = mock(GroqTranscriptionClient.class);
        when(client.transcribe(new byte[] { 1 }, "audio/webm")).thenReturn("Thank you.");
        SpeechToTextService speechService = new SpeechToTextService(new CopilotProperties(), client);

        var response = speechService.transcribe(
            new MockMultipartFile("audio", "clip.webm", "audio/webm", new byte[] { 1 }),
            "user-a"
        );

        assertEquals("", response.text());
    }
}
