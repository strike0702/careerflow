package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.agent.TextToolCallParser;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LlmConfiguration {

    @Bean
    public ChatModel chatModel(
        CopilotProperties properties,
        @Value("${GEMINI_API_KEY:}") String geminiKey,
        @Value("${GROQ_API_KEY:}") String groqKey
    ) {
        if ("groq".equalsIgnoreCase(properties.getLlm().getProvider())) {
            OpenAiApi api = OpenAiApi.builder()
                .baseUrl(properties.getGroq().getBaseUrl())
                .apiKey(groqKey)
                .build();
            OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(properties.getGroq().getModel())
                .build();
            return OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(options)
                .build();
        }

        OpenAiApi api = OpenAiApi.builder()
            .baseUrl(properties.getGemini().getBaseUrl())
            .apiKey(geminiKey)
            .build();
        OpenAiChatOptions options = OpenAiChatOptions.builder()
            .model(properties.getGemini().getModel())
            .build();
        return OpenAiChatModel.builder()
            .openAiApi(api)
            .defaultOptions(options)
            .build();
    }

    @Bean
    public SpringAiLlmProvider springAiLlmProvider(
        ChatModel chatModel,
        ObjectMapper objectMapper,
        TextToolCallParser textToolCallParser,
        ToolUseFailedRecovery toolUseFailedRecovery,
        CopilotProperties properties
    ) {
        return new SpringAiLlmProvider(
            chatModel,
            objectMapper,
            textToolCallParser,
            toolUseFailedRecovery,
            properties
        );
    }
}
