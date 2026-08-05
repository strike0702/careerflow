package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.agent.CopilotTurnScope;
import com.careerflow.copilotservice.agent.ClarificationGate;
import com.careerflow.copilotservice.agent.session.ActionSession;
import com.careerflow.copilotservice.llm.LlmCompletionRequest;
import com.careerflow.copilotservice.llm.LlmCompletionResult;
import com.careerflow.copilotservice.llm.LlmMessage;
import com.careerflow.copilotservice.llm.LlmProvider;
import com.careerflow.copilotservice.llm.LlmToolCall;
import com.careerflow.copilotservice.tools.ToolArgumentSanitizer;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class SlotExtractionLadder {

    private final List<DeterministicSlotExtractor> deterministicExtractors;
    private final LlmProvider llmProvider;
    private final StructuredSlotExtractor structuredSlotExtractor;
    private final ToolRegistry toolRegistry;
    private final SlotCatalog slotCatalog;
    private final ClarificationGate clarificationGate;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    public SlotExtractionLadder(
        TimeOfDaySlotExtractor timeOfDaySlotExtractor,
        RelativeDateSlotExtractor relativeDateSlotExtractor,
        EnumSynonymSlotExtractor enumSynonymSlotExtractor,
        LlmProvider llmProvider,
        StructuredSlotExtractor structuredSlotExtractor,
        ToolRegistry toolRegistry,
        SlotCatalog slotCatalog,
        ClarificationGate clarificationGate,
        ObjectMapper objectMapper,
        MeterRegistry meterRegistry
    ) {
        this.deterministicExtractors = List.of(
            relativeDateSlotExtractor,
            timeOfDaySlotExtractor,
            enumSynonymSlotExtractor
        );
        this.llmProvider = llmProvider;
        this.structuredSlotExtractor = structuredSlotExtractor;
        this.toolRegistry = toolRegistry;
        this.slotCatalog = slotCatalog;
        this.clarificationGate = clarificationGate;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
    }

    public Map<String, Object> fillFromUserMessage(
        ActionSession session,
        String userMessage,
        String systemPrompt,
        List<LlmMessage> history,
        List<Map<String, Object>> toolSchemas
    ) {
        return enrichFromUserMessage(session.toolName(), userMessage, session.collectedArgs(), missing -> {
            if (stillNeedsClarification(session.toolName(), missing.collected())) {
                Map<String, Object> stage1 = runForcedToolCall(
                    session.toolName(),
                    systemPrompt,
                    history,
                    toolSchemas
                );
                if (!stage1.isEmpty()) {
                    mergeCollected(session.toolName(), missing.collected(), stage1);
                    meterRegistry.counter("copilot.slot.filled", "stage", "forced_tool").increment(stage1.size());
                }
            }

            if (stillNeedsClarification(session.toolName(), missing.collected())) {
                List<String> missingSlots = missingSlots(session.toolName(), missing.collected());
                structuredSlotExtractor.extract(systemPrompt, history, session.toolName(), missingSlots)
                    .ifPresent(stage2 -> {
                        mergeCollected(session.toolName(), missing.collected(), stage2);
                        meterRegistry.counter("copilot.slot.filled", "stage", "structured").increment(stage2.size());
                    });
            }
        });
    }

    public Map<String, Object> enrichFromUserMessage(
        String toolName,
        String userMessage,
        Map<String, Object> collectedArgs
    ) {
        return enrichFromUserMessage(toolName, userMessage, collectedArgs, ignored -> {
        });
    }

    private Map<String, Object> enrichFromUserMessage(
        String toolName,
        String userMessage,
        Map<String, Object> collectedArgs,
        java.util.function.Consumer<EnrichmentState> afterDeterministic
    ) {
        Map<String, Object> collected = new LinkedHashMap<>(collectedArgs == null ? Map.of() : collectedArgs);
        List<String> missing = missingSlots(toolName, collected);

        Map<String, Object> stage0 = runDeterministic(userMessage, toolName, missing, collected);
        if (!stage0.isEmpty()) {
            collected.putAll(stage0);
            meterRegistry.counter("copilot.slot.filled", "stage", "deterministic").increment(stage0.size());
        }

        afterDeterministic.accept(new EnrichmentState(collected));
        return Map.copyOf(collected);
    }

    private boolean stillNeedsClarification(String toolName, Map<String, Object> collected) {
        return toolRegistry.findByName(toolName)
            .map(definition -> clarificationGate.evaluate(
                toolName,
                definition,
                collected,
                CopilotTurnScope.userZone()
            ).needsClarification())
            .orElse(false);
    }

    private List<String> missingSlots(String toolName, Map<String, Object> collected) {
        return toolRegistry.findByName(toolName)
            .map(definition -> clarificationGate.evaluate(
                toolName,
                definition,
                collected,
                CopilotTurnScope.userZone()
            ).missingSlots())
            .orElse(List.of());
    }

    private Map<String, Object> runDeterministic(
        String userMessage,
        String toolName,
        List<String> missingSlots,
        Map<String, Object> collectedArgs
    ) {
        Map<String, Object> working = new LinkedHashMap<>(collectedArgs);
        Map<String, Object> merged = new LinkedHashMap<>();
        for (DeterministicSlotExtractor extractor : deterministicExtractors) {
            DeterministicSlotExtractor.ExtractionContext context =
                new DeterministicSlotExtractor.ExtractionContext(toolName, missingSlots, working);
            extractor.extract(userMessage, context).ifPresent(filled -> {
                working.putAll(filled);
                merged.putAll(filled);
            });
        }
        return ToolArgumentSanitizer.stripNullAndBlank(merged);
    }

    private void mergeCollected(String toolName, Map<String, Object> target, Map<String, Object> source) {
        java.util.Set<String> temporalSlots = TemporalSlotTargets.temporalSlotNames(toolName, slotCatalog);
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            String key = entry.getKey();
            if (temporalSlots.contains(key) || !target.containsKey(key) || target.get(key) == null) {
                target.put(key, value);
            }
        }
    }

    private record EnrichmentState(Map<String, Object> collected) {
    }

    private Map<String, Object> runForcedToolCall(
        String toolName,
        String systemPrompt,
        List<LlmMessage> history,
        List<Map<String, Object>> toolSchemas
    ) {
        LlmCompletionResult result = llmProvider.complete(new LlmCompletionRequest(
            systemPrompt,
            history,
            toolSchemas,
            toolName
        ));
        if (result == null) {
            return Map.of();
        }
        for (LlmToolCall call : result.toolCalls()) {
            if (toolName.equals(call.name())) {
                return ToolCallParser.parse(objectMapper, call.argumentsJson());
            }
        }
        return Map.of();
    }

    private static final class ToolCallParser {
        static Map<String, Object> parse(ObjectMapper objectMapper, String argumentsJson) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> args = objectMapper.readValue(argumentsJson, Map.class);
                return com.careerflow.copilotservice.tools.ToolArgumentSanitizer.stripNullAndBlank(args);
            } catch (Exception ex) {
                return Map.of();
            }
        }
    }
}
