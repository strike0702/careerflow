package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.agent.guard.CapabilityDenialGuard;
import com.careerflow.copilotservice.agent.guard.ProseClarificationInterceptor;
import com.careerflow.copilotservice.agent.session.ActionSessionManager;
import com.careerflow.copilotservice.agent.session.InMemoryActionSessionStore;
import com.careerflow.copilotservice.agent.slots.EnumSynonymSlotExtractor;
import com.careerflow.copilotservice.agent.slots.RelativeDateSlotExtractor;
import com.careerflow.copilotservice.agent.slots.SlotCatalog;
import com.careerflow.copilotservice.agent.slots.SlotExtractionLadder;
import com.careerflow.copilotservice.agent.slots.StructuredSlotExtractor;
import com.careerflow.copilotservice.agent.slots.TimeOfDaySlotExtractor;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentComposer;
import com.careerflow.copilotservice.conversation.model.Conversation;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentDecomposer;
import com.careerflow.copilotservice.agent.temporal.TemporalSanityGuard;
import com.careerflow.copilotservice.conversation.model.Message;
import com.careerflow.copilotservice.conversation.service.ConversationService;
import com.careerflow.copilotservice.llm.CopilotLlmException;
import com.careerflow.copilotservice.llm.LlmCompletionRequest;
import com.careerflow.copilotservice.llm.LlmCompletionResult;
import com.careerflow.copilotservice.llm.LlmProvider;
import com.careerflow.copilotservice.llm.LlmToolCall;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.tools.ToolArgumentValidator;
import com.careerflow.copilotservice.tools.ToolExecutor;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.careerflow.copilotservice.tools.routing.RoutedToolSet;
import com.careerflow.copilotservice.tools.routing.RoutingContext;
import com.careerflow.copilotservice.tools.routing.ToolRouter;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AgentOrchestratorTest {

    @Mock
    private ConversationService conversationService;
    @Mock
    private ToolExecutor toolExecutor;
    @Mock
    private LlmProvider llmProvider;
    @Mock
    private SystemPromptBuilder systemPromptBuilder;
    @Mock
    private ToolRouter toolRouter;

    private AgentOrchestrator orchestrator;
    private InMemoryConfirmationStore confirmationStore;
    private ActionSessionManager sessionManager;
    private ToolRegistry toolRegistry;
    private Conversation conversation;
    private UUID conversationId;
    private final List<Message> messages = new ArrayList<>();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        CopilotProperties properties = new CopilotProperties();
        properties.getAgent().setMaxToolsPerRequest(4);
        confirmationStore = new InMemoryConfirmationStore(properties);
        toolRegistry = new ToolRegistry();
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        sessionManager = new ActionSessionManager(new InMemoryActionSessionStore(), meterRegistry);

        when(toolRouter.route(any(RoutingContext.class))).thenReturn(
            new RoutedToolSet(toolRegistry.allToolNames().stream().toList(), false, true)
        );
        when(toolRouter.fullCatalog()).thenReturn(
            new RoutedToolSet(toolRegistry.allToolNames().stream().toList(), true, true)
        );

        CopilotAgentTestFixtures.TemporalStack stack = CopilotAgentTestFixtures.temporalStack();
        ClarificationGate clarificationGate = stack.clarificationGate();
        SlotCatalog slotCatalog = stack.slotCatalog();
        ClarificationQuestionBuilder clarificationQuestionBuilder = new ClarificationQuestionBuilder(slotCatalog);
        SlotExtractionLadder slotExtractionLadder = new SlotExtractionLadder(
            new TimeOfDaySlotExtractor(slotCatalog),
            new RelativeDateSlotExtractor(slotCatalog),
            new EnumSynonymSlotExtractor(slotCatalog),
            llmProvider,
            new StructuredSlotExtractor(llmProvider, slotCatalog, objectMapper),
            toolRegistry,
            slotCatalog,
            clarificationGate,
            objectMapper,
            meterRegistry
        );
        WriteActionCoordinator writeActionCoordinator = new WriteActionCoordinator(
            sessionManager,
            clarificationGate,
            clarificationQuestionBuilder,
            slotExtractionLadder,
            confirmationStore,
            toolRegistry,
            slotCatalog,
            stack.decomposer(),
            stack.composer(),
            llmProvider,
            new ProseClarificationInterceptor(),
            objectMapper
        );

        orchestrator = new AgentOrchestrator(
            conversationService,
            toolRegistry,
            toolExecutor,
            llmProvider,
            confirmationStore,
            sessionManager,
            writeActionCoordinator,
            clarificationQuestionBuilder,
            systemPromptBuilder,
            new TextToolCallParser(toolRegistry, objectMapper),
            toolRouter,
            new CapabilityDenialGuard(),
            stack.composer(),
            objectMapper,
            meterRegistry,
            properties
        );

        conversationId = UUID.randomUUID();
        conversation = new Conversation("user-a", "New chat");
        conversation.setId(conversationId);
    }

    @Test
    void searchThenReplanEmitsWriteConfirmation() {
        String userMessage = "change my snapmint application to interview";
        messages.clear();
        messages.add(Message.userMessage(conversationId, userMessage));

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall("call-search", "search_applications", "{\"company\":\"Snapmint\"}")
            )))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall(
                    "call-update",
                    "update_application_status",
                    "{\"applicationId\":\"607a8404-2397-4a7e-a536-2dba505f4fc5\",\"status\":\"INTERVIEW\"}"
                )
            )));

        when(toolExecutor.execute(eq("user-a"), eq("search_applications"), any(), isNull()))
            .thenAnswer(invocation -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "search_applications",
                    "call-search",
                    "{\"content\":[{\"id\":\"607a8404-2397-4a7e-a536-2dba505f4fc5\",\"companyName\":\"Snapmint\"}]}"
                ));
                return "{\"content\":[{\"id\":\"607a8404-2397-4a7e-a536-2dba505f4fc5\",\"companyName\":\"Snapmint\"}]}";
            });

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, userMessage, null, "idem-1", null, events::add);

        verify(llmProvider, times(2)).complete(any(LlmCompletionRequest.class));
        assertTrue(events.stream().anyMatch(event -> "confirmation_required".equals(event.get("type"))));
    }

    @Test
    void textToolCallPlanEmitsWriteConfirmation() {
        String userMessage = "change my snapmint application to interviewing";
        messages.clear();
        messages.add(Message.userMessage(conversationId, userMessage));

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall(
                    "text-call-update",
                    "update_application_status",
                    "{\"applicationId\":\"607a8404-2397-4a7e-a536-2dba505f4fc5\",\"status\":\"INTERVIEW\"}"
                )
            )));

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, userMessage, null, "idem-2", null, events::add);

        assertTrue(events.stream().anyMatch(event -> "confirmation_required".equals(event.get("type"))));
    }

    @Test
    void companyMutationHeuristicDetectsStatusChangeRequests() {
        assertTrue(UserMutationHeuristic.impliesStatusMutation("change my snapmint application to interview"));
        assertTrue(UserMutationHeuristic.impliesCompanyBasedMutation("change my snapmint application to interview"));
    }

    @Test
    void incompleteScheduleInterviewAsksForClarification() {
        String userMessage = "Schedule my Google interview on Friday";
        messages.clear();
        messages.add(Message.userMessage(conversationId, userMessage));

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall(
                    "call-schedule",
                    "schedule_interview",
                    "{\"applicationId\":\"607a8404-2397-4a7e-a536-2dba505f4fc5\",\"scheduledAt\":\"2026-08-08T00:00:00Z\"}"
                )
            )));

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, userMessage, null, "idem-3", null, events::add);

        assertTrue(events.stream().anyMatch(event -> "message".equals(event.get("type"))));
        assertFalse(events.stream().anyMatch(event -> "confirmation_required".equals(event.get("type"))));
    }

    @Test
    void sessionFollowUpFillsEnumSlotsAndConfirms() {
        sessionManager.open(
            "user-a",
            conversationId,
            "schedule_interview",
            Map.of(
                "applicationId", "aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78",
                "scheduledDate", "2026-08-09",
                "scheduledTime", "07:00:00"
            ),
            List.of("roundType", "mode"),
            "write_call"
        );

        messages.clear();
        messages.add(Message.userMessage(conversationId, "from my grow application schedule interview Friday at 7am"));
        messages.add(Message.assistantMessage(conversationId, "Before I can complete schedule interview, I still need round type and mode."));

        String followUp = "it's a technical round and the mode is remote";

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(conversationService.hasUserMessages(conversationId)).thenReturn(true);
        when(systemPromptBuilder.build(eq("user-a"), anyString(), any())).thenReturn("system prompt with pending");
        when(llmProvider.complete(any(LlmCompletionRequest.class))).thenReturn(new LlmCompletionResult("", List.of()));

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, followUp, null, "idem-schedule", null, events::add);

        assertTrue(
            events.stream().anyMatch(event -> "confirmation_required".equals(event.get("type")))
                || events.stream().anyMatch(event -> "message".equals(event.get("type"))),
            () -> "Expected confirmation or clarification, got: " + events
        );
    }

    @Test
    void openSessionReasksClarificationFromBackend() {
        sessionManager.open(
            "user-a",
            conversationId,
            "schedule_interview",
            Map.of(
                "scheduledDate", "2026-08-09",
                "scheduledTime", "07:00:00"
            ),
            List.of("roundType", "mode"),
            "write_call"
        );

        String userMessage = "schedule interview Friday";
        messages.clear();
        messages.add(Message.userMessage(conversationId, userMessage));

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(conversationService.hasUserMessages(conversationId)).thenReturn(true);
        when(conversationService.hasUserMessages(conversationId)).thenReturn(true);
        when(systemPromptBuilder.build(eq("user-a"), anyString(), any())).thenReturn("system prompt");

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, userMessage, null, "idem-blank", null, events::add);

        Map<String, Object> messageEvent = events.stream()
            .filter(event -> "message".equals(event.get("type")))
            .findFirst()
            .orElseThrow();
        @SuppressWarnings("unchecked")
        Map<String, Object> messageData = (Map<String, Object>) messageEvent.get("data");
        assertTrue(String.valueOf(messageData.get("content")).contains("interview round"));
    }

    @Test
    void confirmWriteUsesStaticFallbackWhenSynthesisThrottled() {
        confirmWriteUsesStaticFallbackWhenSynthesisFails(
            new CopilotLlmException(
                "Shared AI quota reached. Wait a moment and retry.",
                CopilotLlmException.Category.PROVIDER_RATE_LIMIT,
                null
            )
        );
    }

    @Test
    void confirmWriteUsesStaticFallbackWhenCircuitOpen() {
        confirmWriteUsesStaticFallbackWhenSynthesisFails(
            new CopilotLlmException(
                "Copilot is temporarily paused. Please try again shortly.",
                CopilotLlmException.Category.CIRCUIT_OPEN,
                null
            )
        );
    }

    @Test
    void confirmWriteClearsStaleSessionAndSynthesizesInsteadOfReasking() {
        sessionManager.open(
            "user-a",
            conversationId,
            "schedule_interview",
            Map.of(),
            List.of("applicationId", "roundType", "mode", "scheduledDate", "scheduledTime"),
            "write_call"
        );

        messages.clear();
        messages.add(Message.userMessage(conversationId, "schedule groww on Friday at 5pm technical remote"));

        PendingConfirmation confirmation = confirmationStore.create(
            "user-a",
            conversationId,
            "schedule_interview",
            Map.of(
                "applicationId", "aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78",
                "roundType", "TECHNICAL",
                "mode", "REMOTE",
                "scheduledDate", "2026-08-07",
                "scheduledTime", "17:00:00"
            ),
            "idem-confirm-stale",
            "call-schedule"
        );

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(toolExecutor.execute(eq("user-a"), eq("schedule_interview"), any(), eq("idem-confirm-stale")))
            .thenAnswer(invocation -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "schedule_interview",
                    "call-schedule",
                    "{\"id\":\"cc2945e7-505f-4fce-a13b-0c1caff01842\",\"scheduledAt\":\"2026-08-07T11:30:00Z\"}"
                ));
                return "{\"id\":\"cc2945e7-505f-4fce-a13b-0c1caff01842\",\"scheduledAt\":\"2026-08-07T11:30:00Z\"}";
            });

        when(llmProvider.streamFinalAnswer(any(LlmCompletionRequest.class)))
            .thenReturn(Flux.just("Interview scheduled for Groww on Friday at 5pm."));

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, null, confirmation.token(), null, null, events::add);

        String finalContent = events.stream()
            .filter(event -> "message".equals(event.get("type")))
            .map(event -> String.valueOf(((Map<?, ?>) event.get("data")).get("content")))
            .findFirst()
            .orElseThrow();
        assertFalse(finalContent.contains("Before I can complete"));
        assertTrue(finalContent.contains("Interview scheduled"));
        verify(llmProvider, times(0)).complete(any(LlmCompletionRequest.class));
    }

    private void confirmWriteUsesStaticFallbackWhenSynthesisFails(CopilotLlmException synthesisFailure) {
        messages.clear();
        messages.add(Message.userMessage(conversationId, "change snapmint to interviewing"));

        PendingConfirmation confirmation = confirmationStore.create(
            "user-a",
            conversationId,
            "update_application_status",
            Map.of(
                "applicationId", "607a8404-2397-4a7e-a536-2dba505f4fc5",
                "status", "INTERVIEW"
            ),
            "idem-confirm",
            "call-update"
        );

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(toolExecutor.execute(eq("user-a"), eq("update_application_status"), any(), eq("idem-confirm")))
            .thenAnswer(invocation -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "update_application_status",
                    "call-update",
                    "{\"status\":\"INTERVIEW\"}"
                ));
                return "{\"status\":\"INTERVIEW\"}";
            });

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of()));
        when(llmProvider.streamFinalAnswer(any(LlmCompletionRequest.class)))
            .thenReturn(Flux.error(synthesisFailure));

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, null, confirmation.token(), null, null, events::add);

        assertFalse(events.stream().anyMatch(event -> "error".equals(event.get("type"))));
        assertEquals(SynthesisFallbackMessages.AFTER_WRITE, events.stream()
            .filter(event -> "message".equals(event.get("type")))
            .map(event -> ((Map<?, ?>) event.get("data")).get("content"))
            .findFirst()
            .orElseThrow());
    }

    @Test
    void llmProseScheduleIntentUsesBackendClarificationNotSynthesis() {
        String userMessage = "please schedule a interview round for rupeek on saturday";
        String llmProse = """
            Sure! I can set up a new interview for your Rupeek application.
            To create the interview I'll need a few more details:
            Detail\tWhat I need from you
            Time\tThe local time on Saturday.
            Once I have the time, I'll schedule the interview for you.
            """;
        messages.clear();
        messages.add(Message.userMessage(conversationId, userMessage));

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult(llmProse, List.of()))
            .thenReturn(new LlmCompletionResult("", List.of()));

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, userMessage, null, "idem-saturday", "Asia/Kolkata", events::add);

        String clarification = events.stream()
            .filter(event -> "message".equals(event.get("type")))
            .map(event -> String.valueOf(((Map<?, ?>) event.get("data")).get("content")))
            .findFirst()
            .orElseThrow();
        assertTrue(clarification.contains("Before I can complete schedule interview"));
        assertTrue(clarification.contains("time"));
        assertFalse(clarification.contains("What I need from you"));
        verify(llmProvider, never()).streamFinalAnswer(any(LlmCompletionRequest.class));
    }

    @Test
    void readOnlyTurnReusesReplanContentWithoutStreaming() {
        String userMessage = "Which applications need follow-up this week?";
        String synthesis = "### Applications that may need a follow-up this week\n\n| Snapmint | Software Engineer 1 |";
        messages.clear();
        messages.add(Message.userMessage(conversationId, userMessage));

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(conversationService.hasUserMessages(conversationId)).thenReturn(false);
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall("call-search", "search_applications", "{\"status\":\"INTERVIEW\"}")
            )))
            .thenReturn(new LlmCompletionResult(synthesis, List.of()));

        when(toolExecutor.execute(eq("user-a"), eq("search_applications"), any(), isNull()))
            .thenAnswer(invocation -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "search_applications",
                    "call-search",
                    "{\"content\":[{\"companyName\":\"Snapmint\"}]}"
                ));
                return "{\"content\":[{\"companyName\":\"Snapmint\"}]}";
            });

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, userMessage, null, "idem-read", null, events::add);

        verify(llmProvider, times(2)).complete(any(LlmCompletionRequest.class));
        verify(llmProvider, never()).streamFinalAnswer(any(LlmCompletionRequest.class));

        String finalContent = events.stream()
            .filter(event -> "message".equals(event.get("type")))
            .map(event -> String.valueOf(((Map<?, ?>) event.get("data")).get("content")))
            .findFirst()
            .orElseThrow();
        assertTrue(finalContent.contains("Snapmint"));
        assertTrue(events.stream().anyMatch(event -> "token".equals(event.get("type"))));
    }

    @Test
    void blankStreamRecoversViaNonStreamingComplete() {
        String userMessage = "Which applications need follow-up this week?";
        String recovered = "Snapmint, Rupeek, and Groww are in INTERVIEW and may need follow-up.";
        messages.clear();
        messages.add(Message.userMessage(conversationId, userMessage));

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(conversationService.hasUserMessages(conversationId)).thenReturn(false);
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall("call-search", "search_applications", "{\"status\":\"INTERVIEW\"}")
            )))
            .thenReturn(new LlmCompletionResult("", List.of()))
            .thenReturn(new LlmCompletionResult(recovered, List.of()));

        when(toolExecutor.execute(eq("user-a"), eq("search_applications"), any(), isNull()))
            .thenAnswer(invocation -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "search_applications",
                    "call-search",
                    "{\"content\":[{\"companyName\":\"Snapmint\"}]}"
                ));
                return "{\"content\":[{\"companyName\":\"Snapmint\"}]}";
            });

        when(llmProvider.streamFinalAnswer(any(LlmCompletionRequest.class))).thenReturn(Flux.empty());

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, userMessage, null, "idem-recover", null, events::add);

        verify(llmProvider, times(3)).complete(any(LlmCompletionRequest.class));
        verify(llmProvider, times(1)).streamFinalAnswer(any(LlmCompletionRequest.class));

        String finalContent = events.stream()
            .filter(event -> "message".equals(event.get("type")))
            .map(event -> String.valueOf(((Map<?, ?>) event.get("data")).get("content")))
            .findFirst()
            .orElseThrow();
        assertEquals(recovered, finalContent);
    }

    @Test
    void blankStreamAndRecoveryUseContextualFallback() {
        String userMessage = "Which applications need follow-up this week?";
        messages.clear();
        messages.add(Message.userMessage(conversationId, userMessage));

        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(invocation -> List.copyOf(messages));
        when(conversationService.hasUserMessages(conversationId)).thenReturn(false);
        when(systemPromptBuilder.build(eq("user-a"), isNull(), any())).thenReturn("system prompt");

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall("call-search", "search_applications", "{\"status\":\"INTERVIEW\"}")
            )))
            .thenReturn(new LlmCompletionResult("", List.of()))
            .thenReturn(new LlmCompletionResult("", List.of()));

        when(toolExecutor.execute(eq("user-a"), eq("search_applications"), any(), isNull()))
            .thenAnswer(invocation -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "search_applications",
                    "call-search",
                    "{\"content\":[{\"companyName\":\"Snapmint\"}]}"
                ));
                return "{\"content\":[{\"companyName\":\"Snapmint\"}]}";
            });

        when(llmProvider.streamFinalAnswer(any(LlmCompletionRequest.class))).thenReturn(Flux.empty());

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat("user-a", conversationId, userMessage, null, "idem-fallback", null, events::add);

        assertEquals(SynthesisFallbackMessages.AFTER_READ, events.stream()
            .filter(event -> "message".equals(event.get("type")))
            .map(event -> ((Map<?, ?>) event.get("data")).get("content"))
            .findFirst()
            .orElseThrow());
    }
}
