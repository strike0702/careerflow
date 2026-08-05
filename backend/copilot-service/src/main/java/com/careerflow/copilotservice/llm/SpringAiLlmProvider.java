package com.careerflow.copilotservice.llm;

import com.careerflow.copilotservice.agent.TextToolCallParser;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;

public class SpringAiLlmProvider implements LlmProvider {

    private static final Logger log = LoggerFactory.getLogger(SpringAiLlmProvider.class);

    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;
    private final TextToolCallParser textToolCallParser;
    private final ToolUseFailedRecovery toolUseFailedRecovery;
    private final CopilotProperties copilotProperties;

    public SpringAiLlmProvider(
        ChatModel chatModel,
        ObjectMapper objectMapper,
        TextToolCallParser textToolCallParser,
        ToolUseFailedRecovery toolUseFailedRecovery,
        CopilotProperties copilotProperties
    ) {
        this.chatModel = chatModel;
        this.objectMapper = objectMapper;
        this.textToolCallParser = textToolCallParser;
        this.toolUseFailedRecovery = toolUseFailedRecovery;
        this.copilotProperties = copilotProperties;
    }

    @Override
    public LlmCompletionResult complete(LlmCompletionRequest request) {
        Prompt prompt = buildPrompt(request, false);
        logLlmRequest("complete", request, prompt);
        long startedAt = System.currentTimeMillis();

        LlmCompletionResult result;
        try {
            ChatResponse response = chatModel.call(prompt);
            result = toResult(response);
        } catch (RuntimeException ex) {
            result = toolUseFailedRecovery.recover(ex).orElseThrow(() -> ex);
            log.warn(
                "Recovered tool_use_failed via failed_generation parsing: toolCalls={}",
                result.toolCalls().stream()
                    .map(call -> call.name() + "(" + call.argumentsJson() + ")")
                    .toList()
            );
        }

        log.info(
            "LLM completion response: provider={}, model={}, latencyMs={}, content={}, toolCalls={}",
            copilotProperties.getLlm().getProvider(),
            resolveModelName(),
            System.currentTimeMillis() - startedAt,
            result.content(),
            result.toolCalls().stream()
                .map(call -> call.name() + "(" + call.argumentsJson() + ")")
                .toList()
        );
        return result;
    }

    @Override
    public Flux<String> streamFinalAnswer(LlmCompletionRequest request) {
        Prompt prompt = buildPrompt(request, true);
        logLlmRequest("stream", request, prompt);
        long startedAt = System.currentTimeMillis();
        AtomicInteger chunks = new AtomicInteger();
        AtomicInteger emptyChunks = new AtomicInteger();
        AtomicReference<String> finishReason = new AtomicReference<>("");
        StringBuilder streamed = new StringBuilder();

        return chatModel.stream(prompt)
            .mapNotNull(chunk -> {
                chunks.incrementAndGet();
                if (chunk.getResult() == null || chunk.getResult().getOutput() == null) {
                    emptyChunks.incrementAndGet();
                    return null;
                }
                String finish = extractFinishReason(chunk);
                if (finish != null && !finish.isBlank()) {
                    finishReason.set(finish);
                }
                String text = chunk.getResult().getOutput().getText();
                if (text == null || text.isEmpty()) {
                    emptyChunks.incrementAndGet();
                    return null;
                }
                return text;
            })
            .doOnNext(token -> streamed.append(token))
            .doOnComplete(() -> log.info(
                "LLM stream response: provider={}, model={}, latencyMs={}, chunks={}, emptyChunks={}, finishReason={}, content={}",
                copilotProperties.getLlm().getProvider(),
                resolveModelName(),
                System.currentTimeMillis() - startedAt,
                chunks.get(),
                emptyChunks.get(),
                finishReason.get(),
                streamed
            ));
    }

    private String extractFinishReason(ChatResponse chunk) {
        if (chunk.getResult() == null || chunk.getResult().getMetadata() == null) {
            return null;
        }
        return chunk.getResult().getMetadata().getFinishReason();
    }

    private void logLlmRequest(String callType, LlmCompletionRequest request, Prompt prompt) {
        List<String> toolNames = request.toolSchemas().stream()
            .map(schema -> String.valueOf(schema.get("name")))
            .toList();

        log.info(
            "LLM {} request: provider={}, model={}, historyMessages={}, tools={}",
            callType,
            copilotProperties.getLlm().getProvider(),
            resolveModelName(),
            request.history().size(),
            toolNames
        );

        if (log.isDebugEnabled()) {
            log.debug(
                "LLM {} request messages: history={}",
                callType,
                request.history().stream()
                    .map(message -> message.role() + ": " + message.content())
                    .collect(Collectors.toList())
            );
            log.debug(
                "LLM {} prompt payload: {}",
                callType,
                prompt.getInstructions().stream()
                    .filter(message -> !(message instanceof SystemMessage))
                    .map(this::messageToLogLine)
                    .collect(Collectors.toList())
            );
        }
    }

    private String messageToLogLine(Message message) {
        String role = message.getClass().getSimpleName();
        String content = message.getText();
        return role + ": " + content;
    }

    private String resolveModelName() {
        if ("groq".equalsIgnoreCase(copilotProperties.getLlm().getProvider())) {
            return copilotProperties.getGroq().getModel();
        }
        return copilotProperties.getGemini().getModel();
    }

    private AssistantMessage toAssistantMessage(LlmMessage historyMessage) {
        if (historyMessage.isAssistantToolCall()) {
            return new AssistantMessage(
                historyMessage.content() == null ? "" : historyMessage.content(),
                Map.of(),
                List.of(new AssistantMessage.ToolCall(
                    historyMessage.toolCallId(),
                    "function",
                    historyMessage.toolName(),
                    historyMessage.toolArgumentsJson()
                ))
            );
        }
        return new AssistantMessage(historyMessage.content() == null ? "" : historyMessage.content());
    }

    private Prompt buildPrompt(LlmCompletionRequest request, boolean stream) {
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(request.systemPrompt()));

        for (LlmMessage historyMessage : request.history()) {
            switch (historyMessage.role()) {
                case "user" -> messages.add(new UserMessage(historyMessage.content()));
                case "assistant" -> messages.add(toAssistantMessage(historyMessage));
                case "tool" -> messages.add(new ToolResponseMessage(
                    List.of(new ToolResponseMessage.ToolResponse(
                        historyMessage.toolCallId(),
                        historyMessage.toolName(),
                        historyMessage.content()
                    ))
                ));
                default -> throw new IllegalArgumentException("Unsupported message role: " + historyMessage.role());
            }
        }

        List<ToolCallback> callbacks = request.toolSchemas().stream()
            .map(this::toCallback)
            .toList();

        ToolCallingChatOptions.Builder optionsBuilder = ToolCallingChatOptions.builder()
            .toolCallbacks(callbacks)
            .internalToolExecutionEnabled(false);

        if (request.forcedToolName() != null && !request.forcedToolName().isBlank()) {
            optionsBuilder.toolNames(request.forcedToolName());
        }

        ToolCallingChatOptions options = optionsBuilder.build();

        return new Prompt(messages, options);
    }

    private ToolCallback toCallback(Map<String, Object> schema) {
        String name = String.valueOf(schema.get("name"));
        String description = String.valueOf(schema.get("description"));
        @SuppressWarnings("unchecked")
        Map<String, Object> inputSchema = (Map<String, Object>) schema.get("inputSchema");

        Function<Map<String, Object>, String> stub = args ->
            "Tool execution is handled by copilot-service.";

        FunctionToolCallback.Builder<Map<String, Object>, String> builder = FunctionToolCallback.builder(name, stub)
            .description(description)
            .inputType(Map.class);

        if (inputSchema != null && !inputSchema.isEmpty()) {
            builder.inputSchema(toJson(inputSchema));
        }

        return builder.build();
    }

    private LlmCompletionResult toResult(ChatResponse response) {
        Generation generation = response.getResult();
        if (generation == null || generation.getOutput() == null) {
            return new LlmCompletionResult("", List.of());
        }

        AssistantMessage output = generation.getOutput();
        List<LlmToolCall> toolCalls = new ArrayList<>(output.getToolCalls().stream()
            .map(call -> new LlmToolCall(call.id(), call.name(), call.arguments()))
            .toList());

        String rawContent = output.getText() == null ? "" : output.getText();
        if (toolCalls.isEmpty()) {
            TextToolCallParser.ParseResult parsed = textToolCallParser.parse(rawContent);
            toolCalls.addAll(parsed.toolCalls());
            rawContent = parsed.sanitizedContent();
        } else {
            rawContent = textToolCallParser.stripFunctionMarkup(rawContent);
        }

        return new LlmCompletionResult(rawContent, List.copyOf(toolCalls));
    }

    private String toJson(Map<String, Object> schema) {
        try {
            return objectMapper.writeValueAsString(schema == null ? Map.of() : schema);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize tool schema", ex);
        }
    }
}
