package com.careerflow.copilotservice.stt.service;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.stt.dto.TranscriptionResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

@Service
@ConditionalOnProperty(name = "careerflow.copilot.stt.enabled", havingValue = "true", matchIfMissing = true)
public class SpeechToTextService {

    private static final Logger log = LoggerFactory.getLogger(SpeechToTextService.class);

    private static final Set<String> HALLUCINATION_ARTIFACTS = Set.of(
        "thank you.",
        "thank you",
        "thanks for watching.",
        "thanks for watching",
        "you",
        "subtitle",
        "subtitles"
    );

    private final CopilotProperties properties;
    private final GroqTranscriptionClient transcriptionClient;

    public SpeechToTextService(CopilotProperties properties, GroqTranscriptionClient transcriptionClient) {
        this.properties = properties;
        this.transcriptionClient = transcriptionClient;
    }

    public TranscriptionResponse transcribe(MultipartFile audio, String userId) {
        validateAudio(audio);

        byte[] bytes;
        try {
            bytes = audio.getBytes();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not read audio upload");
        }

        long startedAt = System.currentTimeMillis();
        String rawText = transcriptionClient.transcribe(bytes, audio.getContentType());
        long durationMs = System.currentTimeMillis() - startedAt;
        String text = sanitizeTranscript(rawText);

        log.info(
            "STT completed for user {} ({} bytes, {} ms, empty={})",
            userId,
            bytes.length,
            durationMs,
            text.isEmpty()
        );

        return new TranscriptionResponse(text, durationMs);
    }

    private void validateAudio(MultipartFile audio) {
        if (audio == null || audio.isEmpty()) {
            throw new IllegalArgumentException("Audio file is required");
        }

        long size = audio.getSize();
        if (size <= 0) {
            throw new IllegalArgumentException("Audio file is empty");
        }

        long maxBytes = properties.getStt().getMaxFileBytes();
        if (size > maxBytes) {
            throw new IllegalArgumentException("Audio file exceeds maximum size of " + maxBytes + " bytes");
        }

        String contentType = audio.getContentType();
        if (!StringUtils.hasText(contentType) || !contentType.toLowerCase(Locale.ROOT).startsWith("audio/")) {
            throw new IllegalArgumentException("Audio file must have an audio content type");
        }
    }

    private static String sanitizeTranscript(String rawText) {
        if (rawText == null) {
            return "";
        }

        String trimmed = rawText.trim();
        if (trimmed.isEmpty()) {
            return "";
        }

        String normalized = trimmed.toLowerCase(Locale.ROOT);
        if (HALLUCINATION_ARTIFACTS.contains(normalized)) {
            return "";
        }

        return trimmed;
    }
}
