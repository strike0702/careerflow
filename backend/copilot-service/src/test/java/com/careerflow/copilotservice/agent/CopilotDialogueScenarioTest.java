package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.agent.guard.CapabilityDenialGuard;
import com.careerflow.copilotservice.agent.guard.ProseClarificationInterceptor;
import com.careerflow.copilotservice.agent.session.ActionSessionManager;
import com.careerflow.copilotservice.agent.session.InMemoryActionSessionStore;
import com.careerflow.copilotservice.agent.slots.EnumSynonymSlotExtractor;
import com.careerflow.copilotservice.agent.slots.RelativeDateSlotExtractorFactory;
import com.careerflow.copilotservice.agent.slots.SlotCatalog;
import com.careerflow.copilotservice.agent.slots.SlotExtractionLadder;
import com.careerflow.copilotservice.agent.slots.StructuredSlotExtractor;
import com.careerflow.copilotservice.agent.slots.TimeOfDaySlotExtractor;
import com.careerflow.copilotservice.conversation.model.Message;
import com.careerflow.copilotservice.conversation.model.Conversation;
import com.careerflow.copilotservice.conversation.model.Message;
import com.careerflow.copilotservice.conversation.service.ConversationService;
import com.careerflow.copilotservice.llm.LlmCompletionRequest;
import com.careerflow.copilotservice.llm.LlmCompletionResult;
import com.careerflow.copilotservice.llm.LlmProvider;
import com.careerflow.copilotservice.llm.LlmToolCall;
import com.careerflow.copilotservice.shared.config.CopilotProperties;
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

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CopilotDialogueScenarioTest {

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
    private final List<Message> messages = new ArrayList<>();
    private UUID conversationId;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        CopilotProperties properties = new CopilotProperties();
        ToolRegistry toolRegistry = new ToolRegistry();
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ActionSessionManager sessionManager = new ActionSessionManager(new InMemoryActionSessionStore(), meterRegistry);
        Clock wednesday = Clock.fixed(Instant.parse("2026-08-05T06:30:00Z"), ZoneId.of("Asia/Kolkata"));
        CopilotAgentTestFixtures.TemporalStack stack = CopilotAgentTestFixtures.temporalStack(wednesday);
        ClarificationGate clarificationGate = stack.clarificationGate();
        SlotCatalog slotCatalog = stack.slotCatalog();
        ClarificationQuestionBuilder clarificationQuestionBuilder = new ClarificationQuestionBuilder(slotCatalog);
        SlotExtractionLadder slotExtractionLadder = new SlotExtractionLadder(
            new TimeOfDaySlotExtractor(slotCatalog),
            RelativeDateSlotExtractorFactory.create(slotCatalog, wednesday),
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
            new InMemoryConfirmationStore(properties),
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
            new InMemoryConfirmationStore(properties),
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
        conversation = new Conversation("user-a", "Groww interview");
        conversation.setId(conversationId);

        when(toolRouter.route(any(RoutingContext.class))).thenReturn(
            new RoutedToolSet(toolRegistry.allToolNames().stream().toList(), false, true)
        );
        when(toolRouter.fullCatalog()).thenReturn(
            new RoutedToolSet(toolRegistry.allToolNames().stream().toList(), true, true)
        );
        when(systemPromptBuilder.build(eq("user-a"), any(), any())).thenReturn("system prompt");
        when(conversationService.getOwnedConversation(eq("user-a"), eq(conversationId))).thenReturn(conversation);
        when(conversationService.getMessages(conversationId)).thenAnswer(inv -> List.copyOf(messages));
        when(conversationService.hasUserMessages(conversationId)).thenAnswer(inv -> !messages.isEmpty());
        when(conversationService.saveUserMessage(eq(conversationId), any())).thenAnswer(inv -> {
            Message msg = Message.userMessage(conversationId, inv.getArgument(1));
            messages.add(msg);
            return msg;
        });
        when(conversationService.saveAssistantMessage(eq(conversationId), any())).thenAnswer(inv -> {
            Message msg = Message.assistantMessage(conversationId, inv.getArgument(1));
            messages.add(msg);
            return msg;
        });
    }

    @Test
    void growwFridayAsksForTimeThenConfirmsAtFivePm() {
        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall("search", "search_applications", "{\"company\":\"Groww\"}")
            )))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall(
                    "schedule",
                    "schedule_interview",
                    "{\"applicationId\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\"}"
                )
            )));

        when(toolExecutor.execute(eq("user-a"), eq("search_applications"), any(), isNull()))
            .thenAnswer(inv -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "search_applications",
                    "search",
                    "{\"content\":[{\"id\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\",\"companyName\":\"Groww\"}]}",
                    Map.of("company", "Groww")
                ));
                return "{\"content\":[{\"id\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\",\"companyName\":\"Groww\"}]}";
            });

        List<Map<String, Object>> turn1Events = new ArrayList<>();
        orchestrator.handleChat(
            "user-a",
            conversationId,
            "please schedule a interview round for groww on Friday",
            null,
            "idem-groww-1",
            "Asia/Kolkata",
            turn1Events::add
        );

        assertTrue(turn1Events.stream().anyMatch(e -> "message".equals(e.get("type"))));
        String clarification = turn1Events.stream()
            .filter(e -> "message".equals(e.get("type")))
            .map(e -> String.valueOf(((Map<?, ?>) e.get("data")).get("content")))
            .findFirst()
            .orElse("");
        assertTrue(clarification.contains("time"), () -> "Expected time question, got: " + clarification);
        assertTrue(clarification.contains("round"), () -> "Expected round question, got: " + clarification);

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of()));

        List<Map<String, Object>> turn2Events = new ArrayList<>();
        orchestrator.handleChat(
            "user-a",
            conversationId,
            "technical, remote, 5pm",
            null,
            "idem-groww-2",
            "Asia/Kolkata",
            turn2Events::add
        );

        assertTrue(
            turn2Events.stream().anyMatch(e -> "confirmation_required".equals(e.get("type"))),
            () -> "Turn 2 should confirm, got: " + turn2Events
        );

        @SuppressWarnings("unchecked")
        Map<String, Object> confirmationData = turn2Events.stream()
            .filter(e -> "confirmation_required".equals(e.get("type")))
            .map(e -> (Map<String, Object>) e.get("data"))
            .findFirst()
            .orElseThrow();
        @SuppressWarnings("unchecked")
        Map<String, Object> args = (Map<String, Object>) confirmationData.get("arguments");
        assertTrue(String.valueOf(args.get("scheduledAt")).contains("2026-08-07T17:00:00"));
    }

    @Test
    void growwFridayThenBareTimeOpensSessionAndAcceptsFollowUp() {
        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall("search", "search_applications", "{\"company\":\"Groww\"}")
            )))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall(
                    "schedule",
                    "schedule_interview",
                    "{\"applicationId\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\"}"
                )
            )));

        when(toolExecutor.execute(eq("user-a"), eq("search_applications"), any(), isNull()))
            .thenAnswer(inv -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "search_applications",
                    "search",
                    "{\"content\":[{\"id\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\",\"companyName\":\"Groww\"}]}",
                    Map.of("company", "Groww")
                ));
                return "{\"content\":[{\"id\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\",\"companyName\":\"Groww\"}]}";
            });

        orchestrator.handleChat(
            "user-a",
            conversationId,
            "please schedule a interview round for groww on friday",
            null,
            "idem-groww-1",
            "Asia/Kolkata",
            ignored -> {
            }
        );

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of()));

        List<Map<String, Object>> turn2Events = new ArrayList<>();
        orchestrator.handleChat(
            "user-a",
            conversationId,
            "its at 3pm",
            null,
            "idem-groww-2",
            "Asia/Kolkata",
            turn2Events::add
        );

        assertFalse(turn2Events.stream().anyMatch(e -> "confirmation_required".equals(e.get("type"))));
    }

    @Test
    void rupeekSaturdayFirstTurnUsesBackendClarification() {
        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall("search", "search_applications", "{\"company\":\"Rupeek\"}")
            )))
            .thenReturn(new LlmCompletionResult("", List.of()))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall(
                    "schedule",
                    "schedule_interview",
                    "{\"applicationId\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\"}"
                )
            )));

        when(toolExecutor.execute(eq("user-a"), eq("search_applications"), any(), isNull()))
            .thenAnswer(inv -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "search_applications",
                    "search",
                    "{\"content\":[{\"id\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\",\"companyName\":\"Rupeek\"}]}",
                    Map.of("company", "Rupeek")
                ));
                return "{\"content\":[{\"id\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\",\"companyName\":\"Rupeek\"}]}";
            });

        List<Map<String, Object>> events = new ArrayList<>();
        orchestrator.handleChat(
            "user-a",
            conversationId,
            "please schedule a interview round for rupeek on saturday",
            null,
            "idem-rupeek-saturday",
            "Asia/Kolkata",
            events::add
        );

        String clarification = events.stream()
            .filter(e -> "message".equals(e.get("type")))
            .map(e -> String.valueOf(((Map<?, ?>) e.get("data")).get("content")))
            .findFirst()
            .orElseThrow(() -> new AssertionError("Expected clarification, got: " + events));
        assertTrue(clarification.contains("Before I can complete schedule interview"), clarification);
        assertTrue(clarification.contains("time"), clarification);
        assertFalse(clarification.contains("optional"), clarification);
    }

    @Test
    void rupeekFridayThenSaturdayCorrectionSchedulesSaturday() {
        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall("search", "search_applications", "{\"company\":\"Rupeek\"}")
            )))
            .thenReturn(new LlmCompletionResult("", List.of(
                new LlmToolCall(
                    "schedule",
                    "schedule_interview",
                    "{\"applicationId\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\"}"
                )
            )));

        when(toolExecutor.execute(eq("user-a"), eq("search_applications"), any(), isNull()))
            .thenAnswer(inv -> {
                messages.add(Message.toolMessage(
                    conversationId,
                    "search_applications",
                    "search",
                    "{\"content\":[{\"id\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\",\"companyName\":\"Rupeek\"}]}",
                    Map.of("company", "Rupeek")
                ));
                return "{\"content\":[{\"id\":\"aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78\",\"companyName\":\"Rupeek\"}]}";
            });

        orchestrator.handleChat(
            "user-a",
            conversationId,
            "please schedule a interview round for rupeek on Friday",
            null,
            "idem-rupeek-1",
            "Asia/Kolkata",
            ignored -> {
            }
        );

        when(llmProvider.complete(any(LlmCompletionRequest.class)))
            .thenReturn(new LlmCompletionResult("", List.of()));

        List<Map<String, Object>> turn2Events = new ArrayList<>();
        orchestrator.handleChat(
            "user-a",
            conversationId,
            "it's technical round in remote mode, schedule it at 7pm... also not on friday but saturday",
            null,
            "idem-rupeek-2",
            "Asia/Kolkata",
            turn2Events::add
        );

        @SuppressWarnings("unchecked")
        Map<String, Object> confirmationData = turn2Events.stream()
            .filter(e -> "confirmation_required".equals(e.get("type")))
            .map(e -> (Map<String, Object>) e.get("data"))
            .findFirst()
            .orElseThrow(() -> new AssertionError("Expected confirmation, got: " + turn2Events));
        @SuppressWarnings("unchecked")
        Map<String, Object> args = (Map<String, Object>) confirmationData.get("arguments");
        assertTrue(
            String.valueOf(args.get("scheduledAt")).contains("2026-08-08T19:00:00"),
            () -> "Expected Saturday 7pm local, got: " + args.get("scheduledAt")
        );
    }
}
