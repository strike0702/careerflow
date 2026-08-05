package com.careerflow.copilotservice.stt.service;

import com.careerflow.copilotservice.llm.CopilotLlmException;
import com.careerflow.copilotservice.llm.LlmFailureMapper;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.stt.dto.GroqTranscriptionPayload;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(name = "careerflow.copilot.stt.enabled", havingValue = "true", matchIfMissing = true)
public class GroqTranscriptionClient {

    private final RestClient groqAudioRestClient;
    private final CopilotProperties properties;
    private final SttPromptBuilder promptBuilder;
    private final LlmFailureMapper failureMapper;

    public GroqTranscriptionClient(
        @Qualifier("groqAudioRestClient") RestClient groqAudioRestClient,
        CopilotProperties properties,
        SttPromptBuilder promptBuilder,
        LlmFailureMapper failureMapper
    ) {
        this.groqAudioRestClient = groqAudioRestClient;
        this.properties = properties;
        this.promptBuilder = promptBuilder;
        this.failureMapper = failureMapper;
    }

    public String transcribe(byte[] audioBytes, String mimeType) {
        MultipartBodyBuilder bodyBuilder = new MultipartBodyBuilder();
        String filename = resolveFilename(mimeType);
        MediaType contentType = resolveContentType(mimeType);

        bodyBuilder.part("file", new ByteArrayResource(audioBytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        }).contentType(contentType);
        bodyBuilder.part("model", properties.getStt().getModel());
        bodyBuilder.part("response_format", "json");
        bodyBuilder.part("temperature", "0");

        String language = properties.getStt().getLanguage();
        if (StringUtils.hasText(language)) {
            bodyBuilder.part("language", language);
        }

        String prompt = promptBuilder.buildPrompt();
        if (StringUtils.hasText(prompt)) {
            bodyBuilder.part("prompt", prompt);
        }

        try {
            GroqTranscriptionPayload payload = groqAudioRestClient.post()
                .uri("/v1/audio/transcriptions")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(bodyBuilder.build())
                .retrieve()
                .body(GroqTranscriptionPayload.class);

            if (payload == null || payload.text() == null) {
                return "";
            }
            return payload.text();
        } catch (RuntimeException ex) {
            CopilotLlmException mapped = failureMapper.map(ex);
            throw mapped;
        }
    }

    private static String resolveFilename(String mimeType) {
        if (mimeType == null) {
            return "audio.webm";
        }
        String normalized = mimeType.toLowerCase().split(";")[0].trim();
        return switch (normalized) {
            case "audio/mp4", "audio/m4a", "audio/x-m4a" -> "audio.mp4";
            case "audio/ogg" -> "audio.ogg";
            case "audio/wav", "audio/x-wav", "audio/wave" -> "audio.wav";
            case "audio/mpeg", "audio/mp3" -> "audio.mp3";
            default -> "audio.webm";
        };
    }

    private static MediaType resolveContentType(String mimeType) {
        if (mimeType == null || mimeType.isBlank()) {
            return MediaType.parseMediaType("audio/webm");
        }
        return MediaType.parseMediaType(mimeType);
    }
}
