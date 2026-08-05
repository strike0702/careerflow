package com.careerflow.copilotservice.tools;

import com.careerflow.copilotservice.agent.CopilotTurnScope;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentComposer;
import com.careerflow.copilotservice.shared.client.ApplicationClient;
import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import com.careerflow.copilotservice.shared.client.InterviewClient;
import com.careerflow.copilotservice.shared.client.ResumeClient;
import com.careerflow.copilotservice.shared.client.UserClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ToolExecutor {

    private final ApplicationClient applicationClient;
    private final UserClient userClient;
    private final ResumeClient resumeClient;
    private final InterviewClient interviewClient;
    private final ToolRegistry toolRegistry;
    private final ToolArgumentValidator argumentValidator;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;
    private final TemporalArgumentComposer temporalArgumentComposer;

    public ToolExecutor(
        ApplicationClient applicationClient,
        UserClient userClient,
        ResumeClient resumeClient,
        InterviewClient interviewClient,
        ToolRegistry toolRegistry,
        ToolArgumentValidator argumentValidator,
        IdempotencyGuard idempotencyGuard,
        ObjectMapper objectMapper,
        TemporalArgumentComposer temporalArgumentComposer
    ) {
        this.applicationClient = applicationClient;
        this.userClient = userClient;
        this.resumeClient = resumeClient;
        this.interviewClient = interviewClient;
        this.toolRegistry = toolRegistry;
        this.argumentValidator = argumentValidator;
        this.idempotencyGuard = idempotencyGuard;
        this.objectMapper = objectMapper;
        this.temporalArgumentComposer = temporalArgumentComposer;
    }

    public String execute(String userId, String toolName, Map<String, Object> arguments, String idempotencyKey) {
        ToolDefinition definition = toolRegistry.findByName(toolName)
            .orElseThrow(() -> new IllegalArgumentException("Unknown tool: " + toolName));

        Map<String, Object> safeArgs = ApplicationStatusNormalizer.normalizeArguments(
            toolName,
            ToolArgumentSanitizer.stripNullAndBlank(arguments == null ? Map.of() : arguments)
        );
        safeArgs = temporalArgumentComposer.composeForExecution(
            toolName,
            safeArgs,
            CopilotTurnScope.userZone()
        );
        argumentValidator.validate(definition, safeArgs);

        boolean reserved = false;
        if (!definition.readOnly()) {
            if (!idempotencyGuard.tryReserve(userId, toolName, idempotencyKey)) {
                throw new IllegalArgumentException("This action was already executed");
            }
            reserved = true;
        }

        try {
            Object result = dispatch(toolName, safeArgs);
            return toJson(result);
        } catch (FeignException.NotFound ex) {
            if (reserved) {
                idempotencyGuard.release(userId, toolName, idempotencyKey);
            }
            return "{\"error\":\"Resource not found or access denied\"}";
        } catch (FeignException ex) {
            if (reserved) {
                idempotencyGuard.release(userId, toolName, idempotencyKey);
            }
            if (ex.status() == 401 || ex.status() == 403) {
                throw new UpstreamAuthException(toolName, ex.status());
            }
            return "{\"error\":\"Upstream service error\",\"status\":" + ex.status() + "}";
        } catch (RuntimeException ex) {
            if (reserved) {
                idempotencyGuard.release(userId, toolName, idempotencyKey);
            }
            throw ex;
        }
    }

    private Object dispatch(String toolName, Map<String, Object> args) {
        return switch (toolName) {
            case CopilotToolNames.SEARCH_APPLICATIONS -> applicationClient.listApplications(
                stringArg(args, "status"),
                stringArg(args, "company"),
                zeroBasedPageArg(args),
                intArg(args, "size", 10)
            );
            case CopilotToolNames.GET_APPLICATION -> applicationClient.getApplication(uuidArg(args, "applicationId"));
            case CopilotToolNames.GET_DASHBOARD_METRICS -> applicationClient.getDashboard();
            case CopilotToolNames.GET_ACTIVITY_TIMELINE -> applicationClient.getActivities(intArg(args, "limit", 20));
            case CopilotToolNames.GET_CANDIDATE_PROFILE -> userClient.getProfile();
            case CopilotToolNames.GET_CURRENT_USER -> userClient.getCurrentUser();
            case CopilotToolNames.LIST_RESUMES -> resumeClient.listResumes();
            case CopilotToolNames.GET_RESUME -> resumeClient.getResume(uuidArg(args, "resumeId"));
            case CopilotToolNames.LIST_INTERVIEWS -> interviewClient.listInterviews(
                stringArg(args, "status"),
                zeroBasedPageArg(args),
                intArg(args, "size", 10)
            );
            case CopilotToolNames.GET_INTERVIEW -> interviewClient.getInterview(uuidArg(args, "interviewId"));
            case CopilotToolNames.GET_INTERVIEW_STATS -> interviewClient.getStats();
            case CopilotToolNames.GET_INTERVIEW_RETROSPECTIVE ->
                interviewClient.getRetrospective(uuidArg(args, "interviewId"));
            case CopilotToolNames.CREATE_APPLICATION -> applicationClient.createApplication(buildCreateApplicationRequest(args));
            case CopilotToolNames.UPDATE_APPLICATION_STATUS -> applicationClient.updateStatus(
                uuidArg(args, "applicationId"),
                Map.of("status", stringArg(args, "status"))
            );
            case CopilotToolNames.UPSERT_OFFER -> applicationClient.upsertOffer(uuidArg(args, "applicationId"), buildOfferRequest(args));
            case CopilotToolNames.SCHEDULE_INTERVIEW -> interviewClient.scheduleInterview(buildInterviewRequest(args));
            case CopilotToolNames.UPDATE_INTERVIEW -> interviewClient.updateInterview(
                uuidArg(args, "interviewId"),
                buildUpdateInterviewRequest(args)
            );
            case CopilotToolNames.UPDATE_INTERVIEW_STATUS -> interviewClient.updateInterviewStatus(
                uuidArg(args, "interviewId"),
                Map.of("status", stringArg(args, "status"))
            );
            case CopilotToolNames.UPDATE_INTERVIEW_OUTCOME -> interviewClient.updateInterviewOutcome(
                uuidArg(args, "interviewId"),
                Map.of("outcome", stringArg(args, "outcome"))
            );
            case CopilotToolNames.DELETE_INTERVIEW -> {
                interviewClient.deleteInterview(uuidArg(args, "interviewId"));
                yield Map.of("deleted", true);
            }
            case CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE -> interviewClient.upsertRetrospective(
                uuidArg(args, "interviewId"),
                buildRetrospectiveRequest(args)
            );
            case CopilotToolNames.UPDATE_RESUME -> resumeClient.updateResume(
                uuidArg(args, "resumeId"),
                buildUpdateResumeRequest(args)
            );
            case CopilotToolNames.SET_PRIMARY_RESUME -> resumeClient.setPrimaryResume(uuidArg(args, "resumeId"));
            case CopilotToolNames.UPDATE_CANDIDATE_PROFILE -> userClient.updateProfile(buildProfileRequest(args));
            default -> throw new IllegalArgumentException("Unknown tool: " + toolName);
        };
    }

    private Map<String, Object> buildCreateApplicationRequest(Map<String, Object> args) {
        Map<String, Object> request = new HashMap<>();
        putIfPresent(request, args, "companyName");
        putIfPresent(request, args, "jobTitle");
        putIfPresent(request, args, "source");
        putIfPresent(request, args, "location");
        putIfPresent(request, args, "jobUrl");
        putIfPresent(request, args, "status");
        putIfPresent(request, args, "applicationDate");
        putIfPresent(request, args, "notes");
        putIfPresent(request, args, "resumeId");
        return request;
    }

    private Map<String, Object> buildOfferRequest(Map<String, Object> args) {
        Map<String, Object> request = new HashMap<>();
        putIfPresent(request, args, "baseSalary");
        putIfPresent(request, args, "joiningBonus");
        putIfPresent(request, args, "annualBonus");
        putIfPresent(request, args, "stockValue");
        putIfPresent(request, args, "currency");
        putIfPresent(request, args, "joiningDate");
        putIfPresent(request, args, "offerStatus");
        putIfPresent(request, args, "notes");
        return request;
    }

    private Map<String, Object> buildInterviewRequest(Map<String, Object> args) {
        Map<String, Object> request = new HashMap<>();
        putIfPresent(request, args, "applicationId");
        putIfPresent(request, args, "roundType");
        putIfPresent(request, args, "title");
        putIfPresent(request, args, "mode");
        putIfPresent(request, args, "scheduledAt");
        putIfPresent(request, args, "durationMinutes");
        putIfPresent(request, args, "meetingLink");
        putIfPresent(request, args, "location");
        putIfPresent(request, args, "interviewerNames");
        putIfPresent(request, args, "notes");
        return request;
    }

    private Map<String, Object> buildUpdateInterviewRequest(Map<String, Object> args) {
        Map<String, Object> request = new HashMap<>();
        putIfPresent(request, args, "roundType");
        putIfPresent(request, args, "title");
        putIfPresent(request, args, "mode");
        putIfPresent(request, args, "scheduledAt");
        putIfPresent(request, args, "durationMinutes");
        putIfPresent(request, args, "meetingLink");
        putIfPresent(request, args, "location");
        putIfPresent(request, args, "interviewerNames");
        putIfPresent(request, args, "notes");
        return request;
    }

    private Map<String, Object> buildRetrospectiveRequest(Map<String, Object> args) {
        Map<String, Object> request = new HashMap<>();
        putIfPresent(request, args, "whatWentWell");
        putIfPresent(request, args, "whatToImprove");
        putIfPresent(request, args, "questionsAsked");
        putIfPresent(request, args, "selfRating");
        putIfPresent(request, args, "followUpActions");
        return request;
    }

    private Map<String, Object> buildUpdateResumeRequest(Map<String, Object> args) {
        Map<String, Object> request = new HashMap<>();
        putIfPresent(request, args, "label");
        putIfPresent(request, args, "notes");
        putIfPresent(request, args, "primary");
        return request;
    }

    private Map<String, Object> buildProfileRequest(Map<String, Object> args) {
        Map<String, Object> request = new HashMap<>();
        putIfPresent(request, args, "targetRoles");
        putIfPresent(request, args, "targetSalaryMin");
        putIfPresent(request, args, "targetSalaryMax");
        if (args.containsKey("skills")) {
            request.put("skills", args.get("skills"));
        }
        return request;
    }

    private void putIfPresent(Map<String, Object> target, Map<String, Object> source, String key) {
        if (source.containsKey(key) && source.get(key) != null) {
            target.put(key, source.get(key));
        }
    }

    private String stringArg(Map<String, Object> args, String key) {
        Object value = args.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private int intArg(Map<String, Object> args, String key, int defaultValue) {
        Object value = args.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    /**
     * Spring Data pages are 0-based; models often send 1 for the first page.
     */
    private int zeroBasedPageArg(Map<String, Object> args) {
        int page = intArg(args, "page", 0);
        return page >= 1 ? page - 1 : page;
    }

    private UUID uuidArg(Map<String, Object> args, String key) {
        return UUID.fromString(String.valueOf(args.get(key)));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize tool result", ex);
        }
    }
}
