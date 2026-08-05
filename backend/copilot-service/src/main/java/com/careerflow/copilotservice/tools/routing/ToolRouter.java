package com.careerflow.copilotservice.tools.routing;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import com.careerflow.copilotservice.tools.ToolDefinition;
import com.careerflow.copilotservice.tools.ToolRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class ToolRouter {

    private static final double STICKINESS_BONUS = 0.25;

    private final ToolRegistry toolRegistry;
    private final LexicalToolMatcher lexicalToolMatcher;
    private final EmbeddingToolMatcher embeddingToolMatcher;
    private final CopilotProperties properties;
    private final Timer routingTimer;
    private final MeterRegistry meterRegistry;

    public ToolRouter(
        ToolRegistry toolRegistry,
        LexicalToolMatcher lexicalToolMatcher,
        EmbeddingToolMatcher embeddingToolMatcher,
        CopilotProperties properties,
        MeterRegistry meterRegistry
    ) {
        this.toolRegistry = toolRegistry;
        this.lexicalToolMatcher = lexicalToolMatcher;
        this.embeddingToolMatcher = embeddingToolMatcher;
        this.properties = properties;
        this.meterRegistry = meterRegistry;
        this.routingTimer = Timer.builder("copilot.router.latency")
            .description("Tool routing latency")
            .register(meterRegistry);
    }

    public RoutedToolSet route(RoutingContext context) {
        if (!context.routingEnabled() || !properties.getTools().getRouting().isEnabled()) {
            return new RoutedToolSet(List.copyOf(toolRegistry.allToolNames()), false, true);
        }

        return routingTimer.record(() -> routeInternal(context));
    }

    private RoutedToolSet routeInternal(RoutingContext context) {
        CopilotProperties.RoutingProperties routing = properties.getTools().getRouting();
        Map<String, Double> scores = new HashMap<>();
        String routingText = context.routingText();

        for (String coreTool : CopilotToolNames.ALWAYS_ON_CORE) {
            scores.put(coreTool, 1.0);
        }

        mergeScores(scores, lexicalToolMatcher.score(routingText));
        mergeScores(scores, embeddingToolMatcher.score(routingText));
        applyStickiness(context.recentToolNames(), scores);

        List<Map.Entry<String, Double>> ranked = scores.entrySet().stream()
            .sorted(Comparator.<Map.Entry<String, Double>>comparingDouble(Map.Entry::getValue).reversed()
                .thenComparing(Map.Entry::getKey))
            .toList();

        List<String> selected = new ArrayList<>();
        for (Map.Entry<String, Double> entry : ranked) {
            if (entry.getValue() >= routing.getMinConfidence()) {
                selected.add(entry.getKey());
            }
            if (selected.size() >= routing.getMaxTools()) {
                break;
            }
        }

        double topScore = ranked.isEmpty() ? 0.0 : ranked.getFirst().getValue();
        boolean lowConfidence = selected.size() < routing.getMinCandidates() || topScore < routing.getLowConfidence();
        if (lowConfidence) {
            meterRegistry.counter("copilot.router.fallback").increment();
            selected = new ArrayList<>(widenToReads().toolNames());
        }

        LinkedHashSet<String> pinned = new LinkedHashSet<>(selected);
        context.sessionToolName().ifPresent(sessionTool -> {
            pinDomainTools(sessionTool, pinned);
            meterRegistry.counter("copilot.router.session_pinned").increment();
        });

        return new RoutedToolSet(List.copyOf(pinned), lowConfidence, false);
    }

    public RoutedToolSet fullCatalog() {
        return new RoutedToolSet(List.copyOf(toolRegistry.allToolNames()), true, true);
    }

    private RoutedToolSet widenToReads() {
        LinkedHashSet<String> tools = new LinkedHashSet<>(CopilotToolNames.ALWAYS_ON_CORE);
        toolRegistry.allDefinitions().stream()
            .filter(ToolDefinition::readOnly)
            .map(ToolDefinition::name)
            .forEach(tools::add);
        return new RoutedToolSet(List.copyOf(tools), true, false);
    }

    private void pinDomainTools(String sessionTool, Set<String> pinned) {
        pinned.add(sessionTool);
        ToolDomain domain = ToolIntentCatalog.domainFor(sessionTool);
        for (String toolName : ToolIntentCatalog.toolsForDomain(domain)) {
            pinned.add(toolName);
        }
        if (domain == ToolDomain.INTERVIEWS || domain == ToolDomain.APPLICATIONS) {
            pinned.add(CopilotToolNames.SEARCH_APPLICATIONS);
            pinned.add(CopilotToolNames.GET_APPLICATION);
        }
    }

    private void applyStickiness(List<String> recentToolNames, Map<String, Double> scores) {
        int limit = Math.min(properties.getTools().getRouting().getStickinessTurns(), recentToolNames.size());
        for (int index = 0; index < limit; index++) {
            String toolName = recentToolNames.get(recentToolNames.size() - 1 - index);
            double bonus = STICKINESS_BONUS * (limit - index) / (double) limit;
            scores.merge(toolName, bonus, Double::sum);
        }
    }

    private void mergeScores(Map<String, Double> target, Map<String, Double> incoming) {
        for (Map.Entry<String, Double> entry : incoming.entrySet()) {
            target.merge(entry.getKey(), entry.getValue(), Math::max);
        }
    }
}
