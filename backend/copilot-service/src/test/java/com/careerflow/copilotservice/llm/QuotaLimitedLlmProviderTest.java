package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuotaLimitedLlmProviderTest {

    @Mock
    private SpringAiLlmProvider delegate;
    @Mock
    private LlmQuota llmQuota;
    @Mock
    private LlmFailureMapper failureMapper;

    private QuotaLimitedLlmProvider provider;
    private LlmCompletionRequest request;

    @BeforeEach
    void setUp() {
        provider = new QuotaLimitedLlmProvider(delegate, llmQuota, failureMapper);
        request = new LlmCompletionRequest("system", List.of(), List.of());
    }

    @Test
    void completeAcquiresOnceAndDelegates() {
        when(llmQuota.acquire()).thenReturn("member-1");
        when(delegate.complete(request)).thenReturn(new LlmCompletionResult("ok", List.of()));

        LlmCompletionResult result = provider.complete(request);

        assertEquals("ok", result.content());
        verify(llmQuota).acquire();
        verify(delegate).complete(request);
    }

    @Test
    void completeRefundsOnNetworkFailure() {
        ResourceAccessException network = new ResourceAccessException("timeout");
        CopilotLlmException mapped = new CopilotLlmException(
            "network",
            CopilotLlmException.Category.NETWORK,
            network
        );

        when(llmQuota.acquire()).thenReturn("member-1");
        when(delegate.complete(request)).thenThrow(network);
        when(failureMapper.map(network)).thenReturn(mapped);

        assertThrows(CopilotLlmException.class, () -> provider.complete(request));

        verify(llmQuota).refund("member-1");
    }

    @Test
    void completeSetsCooldownOnProviderRateLimit() {
        RuntimeException upstream = new RuntimeException("429");
        CopilotLlmException mapped = new CopilotLlmException(
            "rate limit",
            CopilotLlmException.Category.PROVIDER_RATE_LIMIT,
            upstream
        );

        when(llmQuota.acquire()).thenReturn("member-1");
        when(delegate.complete(request)).thenThrow(upstream);
        when(failureMapper.map(upstream)).thenReturn(mapped);
        when(failureMapper.extractRetryAfter(upstream)).thenReturn(Duration.ofSeconds(7));

        assertThrows(CopilotLlmException.class, () -> provider.complete(request));

        verify(llmQuota).noteProviderRateLimit(Duration.ofSeconds(7));
        verify(llmQuota, never()).refund("member-1");
    }

    @Test
    void streamAcquiresOnlyOnSubscribe() {
        when(llmQuota.acquire()).thenReturn("member-2");
        when(delegate.streamFinalAnswer(request)).thenReturn(Flux.just("a", "b"));

        StepVerifier.create(provider.streamFinalAnswer(request))
            .expectNext("a", "b")
            .verifyComplete();

        verify(llmQuota, times(1)).acquire();
    }
}
