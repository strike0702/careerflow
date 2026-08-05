package com.careerflow.copilotservice.llm;

import reactor.core.publisher.Flux;

public interface LlmProvider {

    LlmCompletionResult complete(LlmCompletionRequest request);

    Flux<String> streamFinalAnswer(LlmCompletionRequest request);
}
