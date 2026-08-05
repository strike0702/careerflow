package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.agent.guard.CapabilityDenialGuard;
import com.careerflow.copilotservice.agent.session.ActionSession;
import com.careerflow.copilotservice.agent.session.ActionSessionManager;
import com.careerflow.copilotservice.agent.session.SessionCloseReason;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentComposer;
import com.careerflow.copilotservice.conversation.model.Conversation;
import com.careerflow.copilotservice.conversation.model.Message;
import com.careerflow.copilotservice.conversation.model.MessageRole;
import com.careerflow.copilotservice.conversation.service.ConversationService;
import com.careerflow.copilotservice.llm.CopilotLlmException;
import com.careerflow.copilotservice.llm.LlmCompletionRequest;
import com.careerflow.copilotservice.llm.LlmCompletionResult;
import com.careerflow.copilotservice.llm.LlmMessage;
import com.careerflow.copilotservice.llm.LlmProvider;
import com.careerflow.copilotservice.llm.LlmToolCall;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.tools.ToolDefinition;
import com.careerflow.copilotservice.tools.ToolExecutor;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.careerflow.copilotservice.tools.UpstreamAuthException;
import com.careerflow.copilotservice.tools.routing.RoutedToolSet;
import com.careerflow.copilotservice.tools.routing.RoutingContext;
import com.careerflow.copilotservice.tools.routing.ToolRouter;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Service
public class AgentOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(AgentOrchestrator.class);

    private final ConversationService conversationService;
    private final ToolRegistry toolRegistry;
    private final ToolExecutor toolExecutor;
    private final LlmProvider llmProvider;
    private final ConfirmationStore confirmationStore;
    private final ActionSessionManager sessionManager;
    private final WriteActionCoordinator writeActionCoordinator;
    private final ClarificationQuestionBuilder clarificationQuestionBuilder;
    private final SystemPromptBuilder systemPromptBuilder;
    private final TextToolCallParser textToolCallParser;
    private final ToolRouter toolRouter;
    private final CapabilityDenialGuard capabilityDenialGuard;
    private final TemporalArgumentComposer temporalArgumentComposer;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final int maxToolsPerRequest;
    private final boolean routingEnabled;

    public AgentOrchestrator(
        ConversationService conversationService,
        ToolRegistry toolRegistry,
        ToolExecutor toolExecutor,
        LlmProvider llmProvider,
        ConfirmationStore confirmationStore,
        ActionSessionManager sessionManager,
        WriteActionCoordinator writeActionCoordinator,
        ClarificationQuestionBuilder clarificationQuestionBuilder,
        SystemPromptBuilder systemPromptBuilder,
        TextToolCallParser textToolCallParser,
        ToolRouter toolRouter,
        CapabilityDenialGuard capabilityDenialGuard,
        TemporalArgumentComposer temporalArgumentComposer,
        ObjectMapper objectMapper,
        MeterRegistry meterRegistry,
        CopilotProperties properties
    ) {
        this.conversationService = conversationService;
        this.toolRegistry = toolRegistry;
        this.toolExecutor = toolExecutor;
        this.llmProvider = llmProvider;
        this.confirmationStore = confirmationStore;
        this.sessionManager = sessionManager;
        this.writeActionCoordinator = writeActionCoordinator;
        this.clarificationQuestionBuilder = clarificationQuestionBuilder;
        this.systemPromptBuilder = systemPromptBuilder;
        this.textToolCallParser = textToolCallParser;
        this.toolRouter = toolRouter;
        this.capabilityDenialGuard = capabilityDenialGuard;
        this.temporalArgumentComposer = temporalArgumentComposer;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        this.maxToolsPerRequest = properties.getAgent().getMaxToolsPerRequest();
        this.routingEnabled = properties.getTools().getRouting().isEnabled();
    }

    public void handleChat(
        String userId,
        UUID conversationId,
        String userMessage,
        String confirmationToken,
        String idempotencyKey,
        String timezone,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        CopilotTurnScope.begin(timezone);
        try {
            handleChatInternal(userId, conversationId, userMessage, confirmationToken, idempotencyKey, eventEmitter);
        } finally {
            CopilotTurnScope.end();
        }
    }

    private void handleChatInternal(
        String userId,
        UUID conversationId,
        String userMessage,
        String confirmationToken,
        String idempotencyKey,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        Conversation conversation = conversationService.getOwnedConversation(userId, conversationId);

        if (confirmationToken != null && !confirmationToken.isBlank()) {
            handleConfirmation(userId, conversation, confirmationToken, eventEmitter);
            return;
        }

        if (userMessage == null || userMessage.isBlank()) {
            throw new IllegalArgumentException("Message is required");
        }

        boolean isFirstUserMessage = !conversationService.hasUserMessages(conversationId);
        conversationService.saveUserMessage(conversationId, userMessage);
        if (isFirstUserMessage) {
            conversationService.updateTitleFromFirstMessage(conversation, userMessage);
        }
        conversationService.touchConversation(conversation);

        runAgentLoop(userId, conversation, eventEmitter, idempotencyKey);
    }

    private void handleConfirmation(
        String userId,
        Conversation conversation,
        String confirmationToken,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        PendingConfirmation confirmation = confirmationStore.consume(userId, confirmationToken);
        if (!confirmation.conversationId().equals(conversation.getId())) {
            throw new IllegalArgumentException("Confirmation does not match conversation");
        }

        Map<String, Object> displayArguments = temporalArgumentComposer.composeForDisplay(
            confirmation.toolName(),
            confirmation.arguments(),
            CopilotTurnScope.userZone()
        );

        emit(eventEmitter, "tool_call", Map.of(
            "toolName", confirmation.toolName(),
            "arguments", displayArguments,
            "toolCallId", confirmation.toolCallId()
        ));

        try {
            String result = toolExecutor.execute(
                userId,
                confirmation.toolName(),
                confirmation.arguments(),
                confirmation.idempotencyKey()
            );
            conversationService.saveToolMessage(
                conversation.getId(),
                confirmation.toolName(),
                confirmation.toolCallId(),
                result,
                confirmation.arguments()
            );
            emit(eventEmitter, "tool_result", Map.of(
                "toolName", confirmation.toolName(),
                "toolCallId", confirmation.toolCallId(),
                "result", result
            ));
        } catch (UpstreamAuthException ex) {
            handleUpstreamAuthFailure(conversation, confirmation.toolName(), confirmation.toolCallId(), ex, eventEmitter);
            return;
        }

        sessionManager.close(userId, conversation.getId(), SessionCloseReason.EXECUTED);
        synthesizeAfterConfirmedWrite(userId, conversation, eventEmitter);
    }

    private void synthesizeAfterConfirmedWrite(
        String userId,
        Conversation conversation,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        List<Message> dbMessages = conversationService.getMessages(conversation.getId());
        String systemPrompt = systemPromptBuilder.build(userId, null, CopilotTurnScope.userZone());
        streamFinalResponse(
            userId,
            conversation,
            toLlmHistory(dbMessages),
            systemPrompt,
            List.of(),
            null,
            buildRoutingText(dbMessages),
            false,
            eventEmitter
        );
    }

    private void runAgentLoop(
        String userId,
        Conversation conversation,
        Consumer<Map<String, Object>> eventEmitter,
        String idempotencyKey
    ) {
        AgentTurnContext ctx = prepareAgentTurn(userId, conversation);

        if (ctx.actionSession().isPresent() && continueOpenSession(userId, conversation, ctx, idempotencyKey, eventEmitter)) {
            return;
        }

        LlmCompletionResult planResult = requestPlan(ctx);
        if (hasRouterMiss(planResult, ctx)) {
            meterRegistry.counter("copilot.router.miss").increment();
            ctx = ctx.withFullCatalog(toolRouter.fullCatalog(), toolRegistry.getLlmToolSchemas());
            planResult = requestPlan(ctx);
        }

        if (planResult.toolCalls().isEmpty()) {
            handleEmptyPlan(userId, conversation, ctx, planResult, idempotencyKey, eventEmitter);
            return;
        }

        ReadToolBatchResult readBatch = executePlannedReadTools(userId, conversation, planResult.toolCalls(), eventEmitter);
        if (readBatch.stopped()) {
            return;
        }

        WritePlan writePlan = resolveWriteToolCalls(ctx, conversation, planResult, readBatch.readsExecuted());
        Optional<WriteActionCoordinator.WriteActionOutcome> outcome = writeActionCoordinator.processWriteCalls(
            userId, conversation, writePlan.writeCalls(), ctx.actionSession(), ctx.lastUserMessage(), idempotencyKey, eventEmitter
        );
        if (outcome.isEmpty() && UserMutationHeuristic.impliesWriteIntent(ctx.lastUserMessage())) {
            outcome = writeActionCoordinator.interceptProseClarification(
                userId,
                conversation,
                ctx.systemPrompt(),
                toLlmHistory(conversationService.getMessages(conversation.getId())),
                ctx.toolSchemas(),
                null,
                capabilityDenialGuard.inferWriteTool(ctx.routingText()),
                ctx.lastUserMessage(),
                idempotencyKey,
                eventEmitter
            );
        }
        if (outcome.isPresent() && emitWriteOutcome(outcome.get(), conversation, eventEmitter)) {
            return;
        }

        streamFinalResponseAfterTools(
            userId, conversation, ctx.systemPrompt(), ctx.routingText(), writePlan.carriedContent(), eventEmitter
        );
    }

    private boolean continueOpenSession(
        String userId,
        Conversation conversation,
        AgentTurnContext ctx,
        String idempotencyKey,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        ActionSession session = ctx.actionSession().orElseThrow();
        Optional<WriteActionCoordinator.WriteActionOutcome> outcome = writeActionCoordinator.continueSession(
            userId, conversation, session, ctx.systemPrompt(), ctx.workingHistory(),
            ctx.toolSchemas(), ctx.lastUserMessage(), idempotencyKey, eventEmitter
        );
        return outcome.isPresent() && emitWriteOutcome(outcome.get(), conversation, eventEmitter);
    }

    private void handleEmptyPlan(
        String userId,
        Conversation conversation,
        AgentTurnContext ctx,
        LlmCompletionResult planResult,
        String idempotencyKey,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        String content = planResult.content();
        Optional<WriteActionCoordinator.WriteActionOutcome> intercepted = writeActionCoordinator.interceptProseClarification(
            userId, conversation, ctx.systemPrompt(), ctx.workingHistory(), ctx.toolSchemas(),
            content, capabilityDenialGuard.inferWriteTool(ctx.routingText()), ctx.lastUserMessage(),
            idempotencyKey, eventEmitter
        );
        if (intercepted.isPresent() && emitWriteOutcome(intercepted.get(), conversation, eventEmitter)) {
            return;
        }

        streamFinalResponse(userId, conversation, ctx.workingHistory(), ctx.systemPrompt(),
            List.of(), content, ctx.routingText(), false, eventEmitter);
    }

    private boolean emitWriteOutcome(
        WriteActionCoordinator.WriteActionOutcome outcome,
        Conversation conversation,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        return switch (outcome.type()) {
            case CLARIFICATION, ASSISTANT_MESSAGE -> {
                respondWithAssistantMessage(conversation, outcome.message(), eventEmitter);
                yield true;
            }
            case CONFIRMATION -> {
                emit(eventEmitter, "tool_call", Map.of(
                    "toolName", outcome.toolName(),
                    "arguments", outcome.arguments(),
                    "toolCallId", outcome.toolCallId()
                ));
                emit(eventEmitter, "confirmation_required", Map.of(
                    "confirmationToken", outcome.confirmation().token(),
                    "toolName", outcome.toolName(),
                    "arguments", outcome.arguments(),
                    "toolCallId", outcome.toolCallId(),
                    "message", "Please confirm this action before I proceed."
                ));
                emit(eventEmitter, "done", Map.of("awaitingConfirmation", true));
                meterRegistry.counter("copilot.clarification.resolved").increment();
                yield true;
            }
        };
    }

    private AgentTurnContext prepareAgentTurn(String userId, Conversation conversation) {
        List<Message> dbMessages = conversationService.getMessages(conversation.getId());
        String lastUserMessage = extractLastUserMessage(dbMessages);
        Optional<ActionSession> actionSession = sessionManager.load(userId, conversation.getId());
        String routingText = buildRoutingText(dbMessages);

        RoutedToolSet routedToolSet = toolRouter.route(new RoutingContext(
            lastUserMessage,
            extractRecentUserMessages(dbMessages, 3),
            extractLastAssistantMessage(dbMessages),
            extractRecentToolNames(dbMessages),
            actionSession.map(ActionSession::toolName),
            routingEnabled
        ));

        String pendingContext = actionSession.map(clarificationQuestionBuilder::buildPendingContext).orElse(null);
        String systemPrompt = systemPromptBuilder.build(userId, pendingContext, CopilotTurnScope.userZone());

        return new AgentTurnContext(
            toLlmHistory(dbMessages),
            lastUserMessage,
            routingText,
            systemPrompt,
            resolveToolSchemas(routedToolSet),
            routedToolSet,
            actionSession
        );
    }

    private List<Map<String, Object>> resolveToolSchemas(RoutedToolSet routedToolSet) {
        if (routedToolSet.fullCatalog()) {
            return toolRegistry.getLlmToolSchemas();
        }
        return toolRegistry.getLlmToolSchemas(routedToolSet.toolNames());
    }

    private LlmCompletionResult requestPlan(AgentTurnContext ctx) {
        return llmProvider.complete(new LlmCompletionRequest(ctx.systemPrompt(), ctx.workingHistory(), ctx.toolSchemas()));
    }

    private boolean hasRouterMiss(LlmCompletionResult planResult, AgentTurnContext ctx) {
        if (ctx.routedToolSet().fullCatalog()) {
            return false;
        }
        Set<String> offered = new HashSet<>(ctx.routedToolSet().toolNames());
        return planResult.toolCalls().stream()
            .map(LlmToolCall::name)
            .anyMatch(name -> toolRegistry.findByName(name).isPresent() && !offered.contains(name));
    }

    private ReadToolBatchResult executePlannedReadTools(
        String userId,
        Conversation conversation,
        List<LlmToolCall> plannedCalls,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        int toolsExecuted = 0;
        Set<String> executedSignatures = new HashSet<>();
        boolean readsExecuted = false;

        for (LlmToolCall toolCall : plannedCalls) {
            if (toolsExecuted >= maxToolsPerRequest) {
                break;
            }
            ToolDefinition definition = toolRegistry.findByName(toolCall.name())
                .orElseThrow(() -> new IllegalArgumentException("Unknown tool: " + toolCall.name()));
            if (definition.requiresConfirmation()) {
                continue;
            }
            ReadToolOutcome outcome = executeReadTool(userId, conversation, toolCall, executedSignatures, eventEmitter);
            if (outcome == ReadToolOutcome.STOPPED) {
                return new ReadToolBatchResult(toolsExecuted, readsExecuted, true, executedSignatures);
            }
            if (outcome == ReadToolOutcome.EXECUTED) {
                readsExecuted = true;
                toolsExecuted++;
            }
        }
        return new ReadToolBatchResult(toolsExecuted, readsExecuted, false, executedSignatures);
    }

    private WritePlan resolveWriteToolCalls(
        AgentTurnContext ctx,
        Conversation conversation,
        LlmCompletionResult initialPlan,
        boolean readsExecuted
    ) {
        List<LlmToolCall> writeCalls = filterWriteToolCalls(initialPlan.toolCalls());
        String carriedContent = null;
        if (shouldReplanWrites(readsExecuted, writeCalls, ctx.actionSession())) {
            List<LlmMessage> updatedHistory = toLlmHistory(conversationService.getMessages(conversation.getId()));
            LlmCompletionResult replanResult = llmProvider.complete(
                new LlmCompletionRequest(ctx.systemPrompt(), updatedHistory, ctx.toolSchemas())
            );
            writeCalls = filterWriteToolCalls(replanResult.toolCalls());
            carriedContent = replanResult.content();
        }
        return new WritePlan(writeCalls, carriedContent);
    }

    private boolean shouldReplanWrites(
        boolean readsExecuted,
        List<LlmToolCall> writeCallsFromPlan,
        Optional<ActionSession> actionSession
    ) {
        if (actionSession.isPresent()) {
            return true;
        }
        if (!writeCallsFromPlan.isEmpty()) {
            return readsExecuted || writeCallsFromPlan.stream()
                .anyMatch(call -> !UserMutationHeuristic.hasTrustworthyApplicationId(call));
        }
        return readsExecuted;
    }

    private List<LlmToolCall> filterWriteToolCalls(List<LlmToolCall> toolCalls) {
        return toolCalls.stream()
            .filter(call -> toolRegistry.findByName(call.name()).map(ToolDefinition::requiresConfirmation).orElse(false))
            .collect(Collectors.toCollection(ArrayList::new));
    }

    private void respondWithAssistantMessage(Conversation conversation, String content, Consumer<Map<String, Object>> eventEmitter) {
        conversationService.saveAssistantMessage(conversation.getId(), content);
        conversationService.touchConversation(conversation);
        meterRegistry.counter("copilot.clarification.asked").increment();
        emit(eventEmitter, "message", Map.of("content", content));
        emit(eventEmitter, "done", Map.of("awaitingConfirmation", false));
    }

    private void streamFinalResponseAfterTools(
        String userId,
        Conversation conversation,
        String systemPrompt,
        String routingText,
        String carriedContent,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        List<LlmMessage> history = toLlmHistory(conversationService.getMessages(conversation.getId()));
        streamFinalResponse(
            userId, conversation, history, systemPrompt, List.of(), carriedContent, routingText, false, eventEmitter
        );
    }

    private void streamFinalResponse(
        String userId,
        Conversation conversation,
        List<LlmMessage> workingHistory,
        String systemPrompt,
        List<Map<String, Object>> toolSchemas,
        String initialContent,
        String routingText,
        boolean denialRetried,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        Optional<ActionSession> openSession = sessionManager.load(userId, conversation.getId());
        if (openSession.isPresent() && !openSession.get().missingSlots().isEmpty()) {
            if (followsSuccessfulConfirmedWrite(conversationService.getMessages(conversation.getId()))) {
                sessionManager.close(userId, conversation.getId(), SessionCloseReason.SUPERSEDED);
            } else {
                String question = clarificationQuestionBuilder.build(
                    openSession.get().toolName(),
                    openSession.get().missingSlots()
                );
                respondWithAssistantMessage(conversation, question, eventEmitter);
                return;
            }
        }

        StringBuilder contentBuilder = new StringBuilder();
        String synthesisSource;
        if (initialContent != null && !initialContent.isBlank()) {
            contentBuilder.append(initialContent);
            emitChunkedContent(eventEmitter, initialContent);
            synthesisSource = "reused";
        } else {
            synthesisSource = "streamed";
            try {
                llmProvider.streamFinalAnswer(new LlmCompletionRequest(systemPrompt, workingHistory, toolSchemas))
                    .doOnNext(token -> {
                        contentBuilder.append(token);
                        emit(eventEmitter, "token", Map.of("content", token));
                    })
                    .blockLast();
            } catch (CopilotLlmException ex) {
                if (CopilotLlmException.isOperationalFailure(ex.category())) {
                    String fallback = SynthesisFallbackMessages.forHistory(workingHistory, toolRegistry);
                    contentBuilder.setLength(0);
                    contentBuilder.append(fallback);
                    emit(eventEmitter, "token", Map.of("content", fallback));
                    synthesisSource = "fallback";
                } else {
                    throw ex;
                }
            }

            if (contentBuilder.isEmpty()) {
                meterRegistry.counter("copilot.synthesis.blank_stream").increment();
                String recovered = recoverBlankStream(systemPrompt, workingHistory);
                if (recovered != null && !recovered.isBlank()) {
                    contentBuilder.append(recovered);
                    emitChunkedContent(eventEmitter, recovered);
                    synthesisSource = "recovered";
                }
            }
        }

        String finalContent = textToolCallParser.parse(contentBuilder.toString()).sanitizedContent().trim();
        if (finalContent.isBlank()) {
            finalContent = SynthesisFallbackMessages.forHistory(workingHistory, toolRegistry);
            meterRegistry.counter("copilot.synthesis.blank_fallback", "reason", "contextual").increment();
            synthesisSource = "fallback";
        }
        meterRegistry.counter("copilot.synthesis.source", "source", synthesisSource).increment();

        if (!denialRetried && capabilityDenialGuard.isCapabilityDenial(finalContent)
            && capabilityDenialGuard.recentIntentSupportsWrite(routingText)) {
            meterRegistry.counter("copilot.capability_denial").increment();
            LlmCompletionResult retry = llmProvider.complete(new LlmCompletionRequest(
                systemPrompt,
                workingHistory,
                toolRegistry.getLlmToolSchemas(),
                capabilityDenialGuard.inferWriteTool(routingText)
            ));
            if (!retry.toolCalls().isEmpty()) {
                Optional<WriteActionCoordinator.WriteActionOutcome> outcome = writeActionCoordinator.processWriteCalls(
                    userId, conversation, filterWriteToolCalls(retry.toolCalls()),
                    sessionManager.load(userId, conversation.getId()), routingText, null, eventEmitter
                );
                if (outcome.isPresent() && emitWriteOutcome(outcome.get(), conversation, eventEmitter)) {
                    return;
                }
            }
        }

        conversationService.saveAssistantMessage(conversation.getId(), finalContent);
        conversationService.touchConversation(conversation);
        emit(eventEmitter, "message", Map.of("content", finalContent));
        emit(eventEmitter, "done", Map.of("awaitingConfirmation", false));
    }

    private void emitChunkedContent(Consumer<Map<String, Object>> eventEmitter, String content) {
        for (String chunk : SynthesisChunker.chunk(content)) {
            emit(eventEmitter, "token", Map.of("content", chunk));
        }
    }

    private String recoverBlankStream(String systemPrompt, List<LlmMessage> workingHistory) {
        try {
            LlmCompletionResult result = llmProvider.complete(
                new LlmCompletionRequest(systemPrompt, workingHistory, List.of())
            );
            return result.content();
        } catch (CopilotLlmException ex) {
            if (CopilotLlmException.isOperationalFailure(ex.category())) {
                return null;
            }
            throw ex;
        }
    }

    private ReadToolOutcome executeReadTool(
        String userId,
        Conversation conversation,
        LlmToolCall toolCall,
        Set<String> executedSignatures,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        String signature = toolCall.name() + ":" + toolCall.argumentsJson();
        if (!executedSignatures.add(signature)) {
            return ReadToolOutcome.SKIPPED;
        }
        Map<String, Object> arguments = ToolCallParser.parseArguments(objectMapper, toolCall.argumentsJson());
        emit(eventEmitter, "tool_call", Map.of("toolName", toolCall.name(), "arguments", arguments, "toolCallId", toolCall.id()));
        try {
            String toolResult = toolExecutor.execute(userId, toolCall.name(), arguments, null);
            conversationService.saveToolMessage(conversation.getId(), toolCall.name(), toolCall.id(), toolResult, arguments);
            emit(eventEmitter, "tool_result", Map.of("toolName", toolCall.name(), "toolCallId", toolCall.id(), "result", toolResult));
            return ReadToolOutcome.EXECUTED;
        } catch (UpstreamAuthException ex) {
            handleUpstreamAuthFailure(conversation, toolCall.name(), toolCall.id(), ex, eventEmitter);
            return ReadToolOutcome.STOPPED;
        }
    }

    private void handleUpstreamAuthFailure(
        Conversation conversation,
        String toolName,
        String toolCallId,
        UpstreamAuthException ex,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        log.warn("Stopping agent loop after HTTP {} from tool {}", ex.status(), toolName);
        String result = ex.toToolResultJson();
        conversationService.saveToolMessage(conversation.getId(), toolName, toolCallId, result, null);
        emit(eventEmitter, "tool_result", Map.of("toolName", toolName, "toolCallId", toolCallId, "result", result));
        List<LlmMessage> history = toLlmHistory(conversationService.getMessages(conversation.getId()));
        streamFinalResponse(
            conversation.getUserId(),
            conversation,
            history,
            systemPromptBuilder.build(conversation.getUserId(), null, CopilotTurnScope.userZone()),
            List.of(),
            ex.userMessage(),
            "",
            false,
            eventEmitter
        );
    }

    private List<LlmMessage> toLlmHistory(List<Message> messages) {
        List<LlmMessage> history = new ArrayList<>();
        for (Message message : messages) {
            if (message.getRole() == MessageRole.USER) {
                history.add(new LlmMessage("user", message.getContent(), null, null));
            } else if (message.getRole() == MessageRole.ASSISTANT) {
                history.add(new LlmMessage("assistant", message.getContent(), null, null));
            } else if (message.getRole() == MessageRole.TOOL) {
                history.add(new LlmMessage("assistant", "", message.getToolCallId(), message.getToolName(),
                    serializeToolArguments(message.getToolArguments())));
                history.add(new LlmMessage("tool", message.getContent(), message.getToolCallId(), message.getToolName()));
            }
        }
        return history;
    }

    private String serializeToolArguments(Map<String, Object> toolArguments) {
        if (toolArguments == null || toolArguments.isEmpty()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(toolArguments);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private boolean followsSuccessfulConfirmedWrite(List<Message> messages) {
        if (messages.isEmpty()) {
            return false;
        }
        Message last = messages.get(messages.size() - 1);
        if (last.getRole() != MessageRole.TOOL || last.getToolName() == null) {
            return false;
        }
        Optional<ToolDefinition> definition = toolRegistry.findByName(last.getToolName());
        if (definition.isEmpty() || !definition.get().requiresConfirmation()) {
            return false;
        }
        String content = last.getContent();
        return content != null && !content.isBlank() && !content.contains("\"error\"");
    }

    private String extractLastUserMessage(List<Message> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).getRole() == MessageRole.USER) {
                return messages.get(i).getContent();
            }
        }
        return "";
    }

    private List<String> extractRecentUserMessages(List<Message> messages, int limit) {
        List<String> recent = new ArrayList<>();
        for (int i = messages.size() - 1; i >= 0 && recent.size() < limit; i--) {
            if (messages.get(i).getRole() == MessageRole.USER) {
                recent.add(messages.get(i).getContent());
            }
        }
        return recent.reversed();
    }

    private String extractLastAssistantMessage(List<Message> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).getRole() == MessageRole.ASSISTANT) {
                return messages.get(i).getContent();
            }
        }
        return "";
    }

    private List<String> extractRecentToolNames(List<Message> messages) {
        List<String> recent = new ArrayList<>();
        for (int i = messages.size() - 1; i >= 0 && recent.size() < 6; i--) {
            Message message = messages.get(i);
            if (message.getRole() == MessageRole.TOOL && message.getToolName() != null) {
                recent.add(message.getToolName());
            }
        }
        return recent;
    }

    private String buildRoutingText(List<Message> messages) {
        StringBuilder text = new StringBuilder();
        for (String userMessage : extractRecentUserMessages(messages, 4)) {
            text.append(userMessage).append(' ');
        }
        String assistant = extractLastAssistantMessage(messages);
        if (!assistant.isBlank()) {
            text.append(assistant);
        }
        return text.toString().trim();
    }

    private void emit(Consumer<Map<String, Object>> eventEmitter, String type, Map<String, Object> data) {
        Map<String, Object> event = new HashMap<>();
        event.put("type", type);
        event.put("data", data);
        eventEmitter.accept(event);
    }

    private record AgentTurnContext(
        List<LlmMessage> workingHistory,
        String lastUserMessage,
        String routingText,
        String systemPrompt,
        List<Map<String, Object>> toolSchemas,
        RoutedToolSet routedToolSet,
        Optional<ActionSession> actionSession
    ) {
        AgentTurnContext withFullCatalog(RoutedToolSet fullCatalog, List<Map<String, Object>> schemas) {
            return new AgentTurnContext(workingHistory, lastUserMessage, routingText, systemPrompt, schemas, fullCatalog, actionSession);
        }
    }

    private record WritePlan(List<LlmToolCall> writeCalls, String carriedContent) {}

    private record ReadToolBatchResult(int toolsExecuted, boolean readsExecuted, boolean stopped, Set<String> executedSignatures) {}

    private enum ReadToolOutcome { SKIPPED, EXECUTED, STOPPED }
}
