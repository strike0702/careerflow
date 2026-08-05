package com.careerflow.copilotservice.llm;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

@Component
@Primary
public class ResilientLlmProvider implements LlmProvider {

    private final QuotaLimitedLlmProvider delegate;
    private final LlmFailureMapper failureMapper;

    public ResilientLlmProvider(QuotaLimitedLlmProvider delegate, LlmFailureMapper failureMapper) {
        this.delegate = delegate;
        this.failureMapper = failureMapper;
    }

    @Override
    @CircuitBreaker(name = "llmProvider")
    @Retry(name = "llmProvider")
    public LlmCompletionResult complete(LlmCompletionRequest request) {
        try {
            return delegate.complete(request);
        } catch (Exception ex) {
            throw failureMapper.map(ex);
        }
    }

    @Override
    @CircuitBreaker(name = "llmProvider")
    @Retry(name = "llmProvider")
    public Flux<String> streamFinalAnswer(LlmCompletionRequest request) {
        return delegate.streamFinalAnswer(request).onErrorMap(failureMapper::map);
    }
}
