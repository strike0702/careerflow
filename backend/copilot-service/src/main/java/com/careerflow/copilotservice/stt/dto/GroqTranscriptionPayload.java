package com.careerflow.copilotservice.stt.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GroqTranscriptionPayload(String text) {
}
