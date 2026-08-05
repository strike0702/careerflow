package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.agent.TextToolCallParser;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ForcedToolChoiceRequestTest {

    @Test
    void forcedToolNameRestrictsToolNamesInPromptOptions() {
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt prompt = invocation.getArgument(0);
            ToolCallingChatOptions options = (ToolCallingChatOptions) prompt.getOptions();
            assertTrue(options.getToolNames().contains("schedule_interview"));
            AssistantMessage message = new AssistantMessage("");
            return new ChatResponse(List.of(new Generation(message)));
        });

        CopilotProperties properties = new CopilotProperties();
        SpringAiLlmProvider provider = new SpringAiLlmProvider(
            chatModel,
            new ObjectMapper(),
            new TextToolCallParser(new ToolRegistry(), new ObjectMapper()),
            new ToolUseFailedRecovery(new ObjectMapper(), new TextToolCallParser(new ToolRegistry(), new ObjectMapper())),
            properties
        );

        provider.complete(new LlmCompletionRequest(
            "system",
            List.of(),
            List.of(Map.of("name", "schedule_interview", "description", "Schedule", "inputSchema", Map.of())),
            "schedule_interview"
        ));
    }
}
