package com.careerflow.copilotservice.tools.routing;

import com.careerflow.copilotservice.shared.config.CopilotProperties;
import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import com.careerflow.copilotservice.tools.ToolRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolRouterSessionPinTest {

    private ToolRouter toolRouter;

    @BeforeEach
    void setUp() {
        CopilotProperties properties = new CopilotProperties();
        properties.getTools().getRouting().setEnabled(true);
        properties.getTools().getRouting().setMaxTools(10);
        toolRouter = new ToolRouter(
            new ToolRegistry(),
            new LexicalToolMatcher(),
            new NoOpEmbeddingToolMatcher(),
            properties,
            new SimpleMeterRegistry()
        );
    }

    @Test
    void sessionToolPinnedEvenForBareTimeUtterance() {
        RoutedToolSet routed = toolRouter.route(new RoutingContext(
            "3pm",
            List.of("schedule interview groww on friday"),
            null,
            List.of("search_applications"),
            Optional.of(CopilotToolNames.SCHEDULE_INTERVIEW),
            true
        ));

        assertTrue(routed.toolNames().contains(CopilotToolNames.SCHEDULE_INTERVIEW));
    }
}
