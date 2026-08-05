package com.careerflow.copilotservice.llm;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

@Component
public class QuotaLimitedLlmProvider implements LlmProvider {

    private final SpringAiLlmProvider delegate;
    private final LlmQuota llmQuota;
    private final LlmFailureMapper failureMapper;

    public QuotaLimitedLlmProvider(
        SpringAiLlmProvider delegate,
        LlmQuota llmQuota,
        LlmFailureMapper failureMapper
    ) {
        this.delegate = delegate;
        this.llmQuota = llmQuota;
        this.failureMapper = failureMapper;
    }

    @Override
    public LlmCompletionResult complete(LlmCompletionRequest request) {
        String member = llmQuota.acquire();
        try {
            return delegate.complete(request);
        } catch (Exception ex) {
            throw handleFailure(ex, member);
        }
    }

    @Override
    public Flux<String> streamFinalAnswer(LlmCompletionRequest request) {
        return Flux.defer(() -> {
            String member = llmQuota.acquire();
            return delegate.streamFinalAnswer(request)
                .onErrorMap(ex -> handleFailure(ex, member));
        });
    }

    private CopilotLlmException handleFailure(Throwable ex, String member) {
        CopilotLlmException mapped = failureMapper.map(ex);
        if (mapped.category() == CopilotLlmException.Category.PROVIDER_RATE_LIMIT) {
            llmQuota.noteProviderRateLimit(failureMapper.extractRetryAfter(ex));
        } else if (mapped.category() == CopilotLlmException.Category.NETWORK) {
            llmQuota.refund(member);
        }
        return mapped;
    }
}
