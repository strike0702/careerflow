package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.agent.TextToolCallParser;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.tools.ToolDefinition;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SpringAiLlmProviderTest {

    @Test
    void passesRegistrySchemaToToolCallback() throws Exception {
        ToolRegistry registry = new ToolRegistry();
        ToolDefinition definition = registry.findByName("update_application_status").orElseThrow();

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("name", definition.name());
        schema.put("description", definition.description());
        schema.put("inputSchema", definition.parametersSchema());

        SpringAiLlmProvider provider = new SpringAiLlmProvider(
            null,
            new ObjectMapper(),
            new TextToolCallParser(new ToolRegistry(), new ObjectMapper()),
            new ToolUseFailedRecovery(new ObjectMapper(), new TextToolCallParser(new ToolRegistry(), new ObjectMapper())),
            new CopilotProperties()
        );
        Method toCallback = SpringAiLlmProvider.class.getDeclaredMethod("toCallback", Map.class);
        toCallback.setAccessible(true);

        ToolCallback callback = (ToolCallback) toCallback.invoke(provider, schema);
        String inputSchema = callback.getToolDefinition().inputSchema();

        assertTrue(inputSchema.contains("applicationId"));
        assertTrue(inputSchema.contains("INTERVIEW"));
        assertTrue(!inputSchema.contains("additionalProperties"));
    }

    @Test
    void streamFinalAnswerPreservesWhitespace() {
        ChatModel chatModel = mock(ChatModel.class);
        CopilotProperties properties = new CopilotProperties();
        SpringAiLlmProvider provider = new SpringAiLlmProvider(
            chatModel,
            new ObjectMapper(),
            new TextToolCallParser(new ToolRegistry(), new ObjectMapper()),
            new ToolUseFailedRecovery(new ObjectMapper(), new TextToolCallParser(new ToolRegistry(), new ObjectMapper())),
            properties
        );

        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(
            chatResponse("I've "),
            chatResponse("located your"),
            chatResponse(" Snapmint application.")
        ));

        LlmCompletionRequest request = new LlmCompletionRequest("system", List.of(), List.of());

        StepVerifier.create(provider.streamFinalAnswer(request))
            .expectNext("I've ")
            .expectNext("located your")
            .expectNext(" Snapmint application.")
            .verifyComplete();
    }

    @Test
    void replaysAssistantToolCallBeforeToolResponse() {
        ChatModel chatModel = mock(ChatModel.class);
        CopilotProperties properties = new CopilotProperties();
        SpringAiLlmProvider provider = new SpringAiLlmProvider(
            chatModel,
            new ObjectMapper(),
            new TextToolCallParser(new ToolRegistry(), new ObjectMapper()),
            new ToolUseFailedRecovery(new ObjectMapper(), new TextToolCallParser(new ToolRegistry(), new ObjectMapper())),
            properties
        );

        when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt prompt = invocation.getArgument(0);
            List<org.springframework.ai.chat.messages.Message> instructions = prompt.getInstructions();
            assertEquals(4, instructions.size());
            assertInstanceOf(AssistantMessage.class, instructions.get(2));
            AssistantMessage toolCallMessage = (AssistantMessage) instructions.get(2);
            assertTrue(toolCallMessage.hasToolCalls());
            assertEquals("search_applications", toolCallMessage.getToolCalls().getFirst().name());
            return Flux.just(chatResponse("Done."));
        });

        LlmCompletionRequest request = new LlmCompletionRequest(
            "system",
            List.of(
                new LlmMessage("user", "find grow", null, null),
                new LlmMessage("assistant", "", "call-search", "search_applications", "{\"company\":\"Grow\"}"),
                new LlmMessage("tool", "{\"content\":[]}", "call-search", "search_applications")
            ),
            List.of()
        );

        StepVerifier.create(provider.streamFinalAnswer(request))
            .expectNext("Done.")
            .verifyComplete();
    }

    private static ChatResponse chatResponse(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
