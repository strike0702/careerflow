package com.careerflow.copilotservice.shared.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "careerflow.copilot")
public class CopilotProperties {

    private LlmProperties llm = new LlmProperties();
    private SttProperties stt = new SttProperties();
    private AgentProperties agent = new AgentProperties();
    private RateLimitProperties rateLimit = new RateLimitProperties();
    private GuardrailProperties guardrails = new GuardrailProperties();
    private ToolsProperties tools = new ToolsProperties();

    @Getter
    @Setter
    public static class LlmProperties {
        private String provider = "groq";
    }

    @Getter
    @Setter
    public static class SttProperties {
        private boolean enabled = true;
        private String baseUrl = "https://api.groq.com/openai";
        private String model = "whisper-large-v3-turbo";
        private String language = "en";
        private long maxFileBytes = 10_485_760L;
        private Duration connectTimeout = Duration.ofSeconds(5);
        private Duration readTimeout = Duration.ofSeconds(30);
        private String prompt = "";
    }

    @Getter
    @Setter
    public static class AgentProperties {
        private int maxToolIterations = 1;
        private int maxToolsPerRequest = 3;
        private long confirmationTtlSeconds = 300;
    }

    @Getter
    @Setter
    public static class RateLimitProperties {
        private int requestsPerMinute = 20;
    }

    @Getter
    @Setter
    public static class GuardrailProperties {
        private String store = "redis";
    }

    @Getter
    @Setter
    public static class ToolsProperties {
        private RoutingProperties routing = new RoutingProperties();
    }

    @Getter
    @Setter
    public static class RoutingProperties {
        private boolean enabled = true;
        private int maxTools = 10;
        private double minConfidence = 0.35;
        private double lowConfidence = 0.20;
        private int minCandidates = 3;
        private int stickinessTurns = 3;
        private EmbeddingProperties embedding = new EmbeddingProperties();
    }

    @Getter
    @Setter
    public static class EmbeddingProperties {
        private boolean enabled = true;
    }

    private GeminiProperties gemini = new GeminiProperties();
    private GroqProperties groq = new GroqProperties();

    public QuotaProperties activeQuota() {
        if ("groq".equalsIgnoreCase(llm.getProvider())) {
            return groq.getQuota();
        }
        return gemini.getQuota();
    }

    public String activeProviderKey() {
        return llm.getProvider().toLowerCase(Locale.ROOT);
    }

    @Getter
    @Setter
    public static class QuotaProperties {
        private boolean enabled = true;
        private int requestsPerMinute = 30;
        private int requestsPerDay = 1000;
        private Duration maxWait = Duration.ofSeconds(2);
    }

    @Getter
    @Setter
    public static class GeminiProperties {
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai";
        private String model = "gemini-2.0-flash";
        private QuotaProperties quota = defaultGeminiQuota();
    }

    private static QuotaProperties defaultGeminiQuota() {
        QuotaProperties quota = new QuotaProperties();
        quota.setRequestsPerMinute(12);
        quota.setRequestsPerDay(180);
        return quota;
    }

    @Getter
    @Setter
    public static class GroqProperties {
        private String baseUrl = "https://api.groq.com/openai";
        private String model = "openai/gpt-oss-120b";
        private QuotaProperties quota = defaultGroqQuota();
    }

    private static QuotaProperties defaultGroqQuota() {
        QuotaProperties quota = new QuotaProperties();
        quota.setRequestsPerMinute(30);
        quota.setRequestsPerDay(1000);
        return quota;
    }
}
