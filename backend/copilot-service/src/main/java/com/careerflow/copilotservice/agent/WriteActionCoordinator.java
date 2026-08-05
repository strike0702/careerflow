package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.agent.guard.ProseClarificationInterceptor;
import com.careerflow.copilotservice.agent.session.ActionSession;
import com.careerflow.copilotservice.agent.session.ActionSessionManager;
import com.careerflow.copilotservice.agent.session.SessionCloseReason;
import com.careerflow.copilotservice.agent.slots.SlotCatalog;
import com.careerflow.copilotservice.agent.slots.SlotExtractionLadder;
import com.careerflow.copilotservice.agent.slots.SlotSpec;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentComposer;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentDecomposer;
import com.careerflow.copilotservice.conversation.model.Conversation;
import com.careerflow.copilotservice.llm.LlmCompletionRequest;
import com.careerflow.copilotservice.llm.LlmCompletionResult;
import com.careerflow.copilotservice.llm.LlmMessage;
import com.careerflow.copilotservice.llm.LlmProvider;
import com.careerflow.copilotservice.llm.LlmToolCall;
import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import com.careerflow.copilotservice.tools.ToolDefinition;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Component
public class WriteActionCoordinator {

    private final ActionSessionManager sessionManager;
    private final ClarificationGate clarificationGate;
    private final ClarificationQuestionBuilder clarificationQuestionBuilder;
    private final SlotExtractionLadder slotExtractionLadder;
    private final ConfirmationStore confirmationStore;
    private final ToolRegistry toolRegistry;
    private final SlotCatalog slotCatalog;
    private final TemporalArgumentDecomposer temporalArgumentDecomposer;
    private final TemporalArgumentComposer temporalArgumentComposer;
    private final LlmProvider llmProvider;
    private final ProseClarificationInterceptor proseInterceptor;
    private final ObjectMapper objectMapper;

    public WriteActionCoordinator(
        ActionSessionManager sessionManager,
        ClarificationGate clarificationGate,
        ClarificationQuestionBuilder clarificationQuestionBuilder,
        SlotExtractionLadder slotExtractionLadder,
        ConfirmationStore confirmationStore,
        ToolRegistry toolRegistry,
        SlotCatalog slotCatalog,
        TemporalArgumentDecomposer temporalArgumentDecomposer,
        TemporalArgumentComposer temporalArgumentComposer,
        LlmProvider llmProvider,
        ProseClarificationInterceptor proseInterceptor,
        ObjectMapper objectMapper
    ) {
        this.sessionManager = sessionManager;
        this.clarificationGate = clarificationGate;
        this.clarificationQuestionBuilder = clarificationQuestionBuilder;
        this.slotExtractionLadder = slotExtractionLadder;
        this.confirmationStore = confirmationStore;
        this.toolRegistry = toolRegistry;
        this.slotCatalog = slotCatalog;
        this.temporalArgumentDecomposer = temporalArgumentDecomposer;
        this.temporalArgumentComposer = temporalArgumentComposer;
        this.llmProvider = llmProvider;
        this.proseInterceptor = proseInterceptor;
        this.objectMapper = objectMapper;
    }

    public Optional<WriteActionOutcome> continueSession(
        String userId,
        Conversation conversation,
        ActionSession session,
        String systemPrompt,
        List<LlmMessage> history,
        List<Map<String, Object>> toolSchemas,
        String lastUserMessage,
        String idempotencyKey,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        if (proseInterceptor.impliesCancel(lastUserMessage)) {
            sessionManager.close(userId, conversation.getId(), SessionCloseReason.CANCELLED);
            return Optional.of(WriteActionOutcome.assistantMessage("Okay, I've cancelled that action."));
        }

        Map<String, Object> merged = slotExtractionLadder.fillFromUserMessage(
            session,
            lastUserMessage,
            systemPrompt,
            history,
            toolSchemas
        );
        merged = temporalArgumentDecomposer.decompose(session.toolName(), merged, CopilotTurnScope.userZone());
        return evaluateAndRespond(
            userId,
            conversation,
            session.toolName(),
            merged,
            session,
            idempotencyKey,
            eventEmitter,
            UUID.randomUUID().toString()
        );
    }

    public Optional<WriteActionOutcome> interceptProseClarification(
        String userId,
        Conversation conversation,
        String systemPrompt,
        List<LlmMessage> history,
        List<Map<String, Object>> toolSchemas,
        String proseContent,
        String inferredTool,
        String userMessage,
        String idempotencyKey,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        boolean proseClarification = proseContent != null && proseInterceptor.isProseClarification(proseContent);
        boolean writeIntent = UserMutationHeuristic.impliesWriteIntent(userMessage);
        if (!proseClarification && !writeIntent) {
            return Optional.empty();
        }

        LlmCompletionResult forced = llmProvider.complete(new LlmCompletionRequest(
            systemPrompt,
            history,
            toolSchemas,
            inferredTool
        ));

        Map<String, Object> args = new LinkedHashMap<>();
        String toolCallId = UUID.randomUUID().toString();
        for (LlmToolCall call : forced.toolCalls()) {
            if (inferredTool.equals(call.name())) {
                args.putAll(ToolCallParser.parseArguments(objectMapper, call.argumentsJson()));
                toolCallId = call.id();
                break;
            }
        }
        args = slotExtractionLadder.enrichFromUserMessage(inferredTool, userMessage, args);
        args = temporalArgumentDecomposer.decompose(inferredTool, args, CopilotTurnScope.userZone());
        return evaluateAndRespond(
            userId,
            conversation,
            inferredTool,
            args,
            null,
            idempotencyKey,
            eventEmitter,
            toolCallId
        );
    }

    public Optional<WriteActionOutcome> processWriteCalls(
        String userId,
        Conversation conversation,
        List<LlmToolCall> writeCalls,
        Optional<ActionSession> existingSession,
        String userMessage,
        String idempotencyKey,
        Consumer<Map<String, Object>> eventEmitter
    ) {
        for (LlmToolCall toolCall : writeCalls) {
            Map<String, Object> arguments = ToolCallParser.parseArguments(objectMapper, toolCall.argumentsJson());
            if (existingSession.isPresent() && existingSession.get().toolName().equals(toolCall.name())) {
                arguments = sessionManager.mergeArgs(existingSession.get(), arguments);
            }
            arguments = slotExtractionLadder.enrichFromUserMessage(toolCall.name(), userMessage, arguments);
            arguments = temporalArgumentDecomposer.decompose(toolCall.name(), arguments, CopilotTurnScope.userZone());
            return evaluateAndRespond(
                userId,
                conversation,
                toolCall.name(),
                arguments,
                existingSession.orElse(null),
                idempotencyKey,
                eventEmitter,
                toolCall.id()
            );
        }
        return Optional.empty();
    }

    private Optional<WriteActionOutcome> evaluateAndRespond(
        String userId,
        Conversation conversation,
        String toolName,
        Map<String, Object> arguments,
        ActionSession existingSession,
        String idempotencyKey,
        Consumer<Map<String, Object>> eventEmitter,
        String toolCallId
    ) {
        ToolDefinition definition = toolRegistry.findByName(toolName).orElseThrow();
        ClarificationGate.ClarificationResult clarification = clarificationGate.evaluate(
            toolName,
            definition,
            arguments,
            CopilotTurnScope.userZone()
        );

        if (clarification.needsClarification()) {
            int rounds = existingSession == null ? 0 : existingSession.rounds();
            if (rounds >= ClarificationGate.MAX_ROUNDS) {
                sessionManager.close(userId, conversation.getId(), SessionCloseReason.ABANDONED);
                return Optional.of(WriteActionOutcome.assistantMessage(
                    ClarificationQuestionBuilder.abandonmentMessage(toolName)));
            }
            String question = clarificationQuestionBuilder.build(toolName, clarification.missingSlots());
            if (existingSession == null) {
                sessionManager.open(
                    userId,
                    conversation.getId(),
                    toolName,
                    arguments,
                    clarification.missingSlots(),
                    "write_call"
                );
            } else {
                sessionManager.update(userId, existingSession, arguments, clarification.missingSlots(), question);
            }
            return Optional.of(WriteActionOutcome.clarification(question));
        }

        sessionManager.close(userId, conversation.getId(), SessionCloseReason.RESOLVED);
        String effectiveKey = idempotencyKey != null && !idempotencyKey.isBlank()
            ? idempotencyKey
            : UUID.randomUUID().toString();
        PendingConfirmation confirmation = confirmationStore.create(
            userId,
            conversation.getId(),
            toolName,
            arguments,
            effectiveKey,
            toolCallId
        );
        Map<String, Object> displayArguments = temporalArgumentComposer.composeForDisplay(
            toolName,
            arguments,
            CopilotTurnScope.userZone()
        );
        return Optional.of(WriteActionOutcome.confirmation(confirmation, toolName, displayArguments, toolCallId));
    }

    private List<String> defaultMissingSlots(String toolName) {
        if (CopilotToolNames.SCHEDULE_INTERVIEW.equals(toolName)) {
            return slotCatalog.specsFor(toolName).stream()
                .filter(SlotSpec::requiredForExecution)
                .map(SlotSpec::name)
                .collect(Collectors.toList());
        }
        return List.of("applicationId");
    }

    public record WriteActionOutcome(
        OutcomeType type,
        String message,
        PendingConfirmation confirmation,
        String toolName,
        Map<String, Object> arguments,
        String toolCallId
    ) {
        enum OutcomeType { CLARIFICATION, CONFIRMATION, ASSISTANT_MESSAGE }

        static WriteActionOutcome clarification(String message) {
            return new WriteActionOutcome(OutcomeType.CLARIFICATION, message, null, null, Map.of(), null);
        }

        static WriteActionOutcome assistantMessage(String message) {
            return new WriteActionOutcome(OutcomeType.ASSISTANT_MESSAGE, message, null, null, Map.of(), null);
        }

        static WriteActionOutcome confirmation(
            PendingConfirmation confirmation,
            String toolName,
            Map<String, Object> arguments,
            String toolCallId
        ) {
            return new WriteActionOutcome(OutcomeType.CONFIRMATION, null, confirmation, toolName, arguments, toolCallId);
        }
    }
}
