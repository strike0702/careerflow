package com.careerflow.copilotservice.tools.routing;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.tools.ToolRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolRouterRecallTest {

    private ToolRouter toolRouter;
    private ToolRegistry toolRegistry;

    @BeforeEach
    void setUp() {
        toolRegistry = new ToolRegistry();
        CopilotProperties properties = new CopilotProperties();
        properties.getTools().getRouting().setEnabled(true);
        properties.getTools().getRouting().setMaxTools(10);
        toolRouter = new ToolRouter(
            toolRegistry,
            new LexicalToolMatcher(),
            new NoOpEmbeddingToolMatcher(),
            properties,
            new SimpleMeterRegistry()
        );
    }

    @Test
    void recallAtTenMeetsThresholdOnRepresentativeUtterances() {
        List<RoutingFixture> fixtures = List.of(
            new RoutingFixture("show my applications", Set.of("search_applications")),
            new RoutingFixture("dashboard metrics", Set.of("get_dashboard_metrics")),
            new RoutingFixture("recent activity timeline", Set.of("get_activity_timeline")),
            new RoutingFixture("update my profile skills", Set.of("update_candidate_profile", "get_candidate_profile")),
            new RoutingFixture("schedule interview for google", Set.of("schedule_interview", "search_applications")),
            new RoutingFixture("reschedule my interview to tuesday", Set.of("update_interview", "list_interviews")),
            new RoutingFixture("delete interview", Set.of("delete_interview", "list_interviews")),
            new RoutingFixture("write interview retrospective", Set.of("upsert_interview_retrospective")),
            new RoutingFixture("set primary resume", Set.of("set_primary_resume", "list_resumes")),
            new RoutingFixture("add offer details", Set.of("upsert_offer", "get_application")),
            new RoutingFixture("change snapmint to interview", Set.of("update_application_status", "search_applications")),
            new RoutingFixture("list resumes", Set.of("list_resumes")),
            new RoutingFixture("upcoming interviews", Set.of("list_interviews")),
            new RoutingFixture("2pm technical remote", Set.of("schedule_interview"), Optional.of("schedule_interview"))
        );

        int hits = 0;
        for (RoutingFixture fixture : fixtures) {
            RoutedToolSet routed = toolRouter.route(new RoutingContext(
                fixture.utterance(),
                List.of(),
                null,
                List.of(),
                fixture.pendingTool(),
                true
            ));
            Set<String> offered = routed.toolNames().stream().collect(Collectors.toSet());
            assertTrue(
                fixture.expectedTools().stream().anyMatch(offered::contains),
                () -> fixture.utterance() + " expected one of " + fixture.expectedTools() + " but got " + offered
            );
            hits++;
        }

        assertTrue(hits >= fixtures.size() * 0.98);
    }

    private record RoutingFixture(
        String utterance,
        Set<String> expectedTools,
        Optional<String> pendingTool
    ) {
        RoutingFixture(String utterance, Set<String> expectedTools) {
            this(utterance, expectedTools, Optional.empty());
        }
    }
}
