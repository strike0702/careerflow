package com.careerflow.copilotservice.stt.config;

import com.careerflow.copilotservice.llm.CopilotLlmException;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

@Configuration
@ConditionalOnProperty(name = "careerflow.copilot.stt.enabled", havingValue = "true", matchIfMissing = true)
public class SttConfiguration {

    @Bean
    RestClient groqAudioRestClient(
        CopilotProperties properties,
        @Value("${GROQ_API_KEY:}") String groqApiKey
    ) {
        if (!StringUtils.hasText(groqApiKey)) {
            throw new CopilotLlmException(
                "GROQ_API_KEY is required for speech-to-text. Set it in copilot-service .env.",
                CopilotLlmException.Category.CONFIG,
                null
            );
        }

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) properties.getStt().getConnectTimeout().toMillis());
        requestFactory.setReadTimeout((int) properties.getStt().getReadTimeout().toMillis());

        return RestClient.builder()
            .baseUrl(properties.getStt().getBaseUrl())
            .defaultHeader("Authorization", "Bearer " + groqApiKey)
            .requestFactory(requestFactory)
            .build();
    }
}
