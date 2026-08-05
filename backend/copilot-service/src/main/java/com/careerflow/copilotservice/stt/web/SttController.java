package com.careerflow.copilotservice.stt.web;

import com.careerflow.copilotservice.shared.guardrails.RateLimiter;
import com.careerflow.copilotservice.stt.dto.TranscriptionResponse;
import com.careerflow.copilotservice.stt.service.SpeechToTextService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/copilot")
@ConditionalOnProperty(name = "careerflow.copilot.stt.enabled", havingValue = "true", matchIfMissing = true)
public class SttController {

    private final SpeechToTextService speechToTextService;
    private final RateLimiter rateLimiter;

    public SttController(SpeechToTextService speechToTextService, RateLimiter rateLimiter) {
        this.speechToTextService = speechToTextService;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping(value = "/stt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TranscriptionResponse transcribe(
        @AuthenticationPrincipal Jwt jwt,
        @RequestPart("audio") MultipartFile audio
    ) {
        rateLimiter.checkAllowed(jwt.getSubject());
        return speechToTextService.transcribe(audio, jwt.getSubject());
    }
}
