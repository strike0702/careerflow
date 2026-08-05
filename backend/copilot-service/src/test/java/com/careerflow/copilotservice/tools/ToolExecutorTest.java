package com.careerflow.copilotservice.tools;

import com.careerflow.copilotservice.agent.CopilotAgentTestFixtures;
import com.careerflow.copilotservice.agent.CopilotTurnScope;
import com.careerflow.copilotservice.shared.client.ApplicationClient;
import com.careerflow.copilotservice.shared.client.InterviewClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ToolExecutorTest {

    @Mock
    private ApplicationClient applicationClient;
    @Mock
    private InterviewClient interviewClient;

    private ToolExecutor toolExecutor;

    @BeforeEach
    void setUp() {
        CopilotAgentTestFixtures.TemporalStack stack = CopilotAgentTestFixtures.temporalStack();
        toolExecutor = new ToolExecutor(
            applicationClient,
            null,
            null,
            interviewClient,
            new ToolRegistry(),
            new ToolArgumentValidator(new ObjectMapper()),
            new InMemoryIdempotencyGuard(),
            new ObjectMapper(),
            stack.composer()
        );
    }

    @AfterEach
    void tearDown() {
        CopilotTurnScope.end();
    }

    @Test
    void mapsNotFoundToSafeToolResult() {
        UUID applicationId = UUID.randomUUID();
        Request request = Request.create(
            Request.HttpMethod.GET,
            "/api/v1/applications/" + applicationId,
            Collections.emptyMap(),
            null,
            StandardCharsets.UTF_8,
            new RequestTemplate()
        );

        when(applicationClient.getApplication(eq(applicationId)))
            .thenThrow(new FeignException.NotFound("not found", request, null, Collections.emptyMap()));

        String result = toolExecutor.execute(
            "user-a",
            "get_application",
            Map.of("applicationId", applicationId.toString()),
            null
        );

        assertTrue(result.contains("not found"));
    }

    @Test
    void scheduleInterview_convertsLocalSlotsOnceAtExecutionBoundary() {
        CopilotTurnScope.begin("Asia/Kolkata");
        UUID applicationId = UUID.fromString("607a8404-2397-4a7e-a536-2dba505f4fc5");
        when(interviewClient.scheduleInterview(any())).thenReturn(Map.of("id", UUID.randomUUID().toString()));

        toolExecutor.execute(
            "user-a",
            "schedule_interview",
            Map.of(
                "applicationId", applicationId.toString(),
                "roundType", "TECHNICAL",
                "mode", "REMOTE",
                "scheduledDate", "2026-08-07",
                "scheduledTime", "17:00:00"
            ),
            "idem-schedule"
        );

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(interviewClient).scheduleInterview(captor.capture());
        assertEquals("2026-08-07T11:30:00Z", captor.getValue().get("scheduledAt"));
    }

    @Test
    void updateApplicationStatus_callsApplicationClientWithNormalizedStatus() {
        UUID applicationId = UUID.fromString("607a8404-2397-4a7e-a536-2dba505f4fc5");
        when(applicationClient.updateStatus(eq(applicationId), eq(Map.of("status", "INTERVIEW"))))
            .thenReturn(Map.of("id", applicationId.toString(), "status", "INTERVIEW"));

        String result = toolExecutor.execute(
            "user-a",
            "update_application_status",
            Map.of("applicationId", applicationId.toString(), "status", "INTERVIEW"),
            "idem-1"
        );

        assertTrue(result.contains("INTERVIEW"));
    }

    @Test
    void searchApplications_normalizesOneBasedPageToZeroBased() {
        when(applicationClient.listApplications(null, "Groww", 0, 10))
            .thenReturn(Map.of("content", Collections.singletonList(Map.of("companyName", "Groww"))));

        toolExecutor.execute(
            "user-a",
            "search_applications",
            Map.of("company", "Groww", "page", 1),
            null
        );

        verify(applicationClient).listApplications(null, "Groww", 0, 10);
    }

    @Test
    void throwsOnUnauthorizedUpstreamResponse() {
        Request request = Request.create(
            Request.HttpMethod.GET,
            "/api/v1/applications",
            Collections.emptyMap(),
            null,
            StandardCharsets.UTF_8,
            new RequestTemplate()
        );

        when(applicationClient.listApplications(any(), any(), any(int.class), any(int.class)))
            .thenThrow(new FeignException.Unauthorized("unauthorized", request, null, Collections.emptyMap()));

        assertThrows(
            UpstreamAuthException.class,
            () -> toolExecutor.execute("user-a", "search_applications", Map.of(), null)
        );
    }
}
