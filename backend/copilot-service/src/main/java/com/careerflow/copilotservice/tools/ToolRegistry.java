package com.careerflow.copilotservice.tools;

import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class ToolRegistry {

    private final Map<String, ToolDefinition> toolsByName;
    @Getter
    private final List<Map<String, Object>> llmToolSchemas;

    public ToolRegistry() {
        this.toolsByName = buildTools();
        this.llmToolSchemas = toolsByName.values().stream().map(this::toLlmSchema).toList();
    }

    public Optional<ToolDefinition> findByName(String name) {
        return Optional.ofNullable(toolsByName.get(name));
    }

    public Set<String> allToolNames() {
        return Set.copyOf(toolsByName.keySet());
    }

    public List<Map<String, Object>> getLlmToolSchemas(Collection<String> toolNames) {
        return toolNames.stream()
            .map(toolsByName::get)
            .filter(definition -> definition != null)
            .map(this::toLlmSchema)
            .toList();
    }

    public List<ToolDefinition> allDefinitions() {
        return List.copyOf(toolsByName.values());
    }

    public boolean isReadOnly(String toolName) {
        return findByName(toolName).map(ToolDefinition::readOnly).orElse(false);
    }

    private Map<String, Object> toLlmSchema(ToolDefinition definition) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("name", definition.name());
        schema.put("description", definition.description());
        schema.put("inputSchema", llmInputSchema(definition));
        return Map.copyOf(schema);
    }

    private static Map<String, Object> llmInputSchema(ToolDefinition definition) {
        List<String> required = definition.effectiveLlmRequired();
        Map<String, Object> copy = new LinkedHashMap<>(definition.parametersSchema());
        if (required.isEmpty()) {
            copy.remove("required");
        } else {
            copy.put("required", required);
        }
        return Map.copyOf(copy);
    }

    private static Map<String, ToolDefinition> buildTools() {
        Map<String, ToolDefinition> tools = new LinkedHashMap<>();

        tools.put(CopilotToolNames.SEARCH_APPLICATIONS, new ToolDefinition(
            CopilotToolNames.SEARCH_APPLICATIONS,
            "Search applications. Use first when user names a company and you need its UUID.",
            objectSchema(Map.of(
                "status", enumProperty(List.of(
                    "WISHLIST", "APPLIED", "ASSESSMENT", "INTERVIEW", "OFFERED", "HIRED", "REJECTED", "WITHDRAWN"
                )),
                "company", stringProperty("Company name")
            ), List.of()),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_APPLICATION, new ToolDefinition(
            CopilotToolNames.GET_APPLICATION,
            "Get one application with offer and recent activity.",
            objectSchema(Map.of(
                "applicationId", uuidProperty("Application UUID")
            ), List.of("applicationId")),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_DASHBOARD_METRICS, new ToolDefinition(
            CopilotToolNames.GET_DASHBOARD_METRICS,
            "Get dashboard pipeline metrics.",
            objectSchema(Map.of(), List.of()),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_ACTIVITY_TIMELINE, new ToolDefinition(
            CopilotToolNames.GET_ACTIVITY_TIMELINE,
            "Get recent activity timeline.",
            objectSchema(Map.of(
                "limit", integerProperty("Max entries")
            ), List.of()),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_CANDIDATE_PROFILE, new ToolDefinition(
            CopilotToolNames.GET_CANDIDATE_PROFILE,
            "Get candidate profile.",
            objectSchema(Map.of(), List.of()),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_CURRENT_USER, new ToolDefinition(
            CopilotToolNames.GET_CURRENT_USER,
            "Get current authenticated user account.",
            objectSchema(Map.of(), List.of()),
            true,
            false
        ));

        tools.put(CopilotToolNames.LIST_RESUMES, new ToolDefinition(
            CopilotToolNames.LIST_RESUMES,
            "List resume versions.",
            objectSchema(Map.of(), List.of()),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_RESUME, new ToolDefinition(
            CopilotToolNames.GET_RESUME,
            "Get one resume version.",
            objectSchema(Map.of(
                "resumeId", uuidProperty("Resume UUID")
            ), List.of("resumeId")),
            true,
            false
        ));

        tools.put(CopilotToolNames.LIST_INTERVIEWS, new ToolDefinition(
            CopilotToolNames.LIST_INTERVIEWS,
            "List scheduled interviews.",
            objectSchema(Map.of(
                "status", enumProperty(List.of("SCHEDULED", "COMPLETED", "CANCELLED", "RESCHEDULED", "NO_SHOW"))
            ), List.of()),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_INTERVIEW, new ToolDefinition(
            CopilotToolNames.GET_INTERVIEW,
            "Get one interview detail.",
            objectSchema(Map.of(
                "interviewId", uuidProperty("Interview UUID")
            ), List.of("interviewId")),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_INTERVIEW_STATS, new ToolDefinition(
            CopilotToolNames.GET_INTERVIEW_STATS,
            "Get interview statistics.",
            objectSchema(Map.of(), List.of()),
            true,
            false
        ));

        tools.put(CopilotToolNames.GET_INTERVIEW_RETROSPECTIVE, new ToolDefinition(
            CopilotToolNames.GET_INTERVIEW_RETROSPECTIVE,
            "Get interview retrospective notes.",
            objectSchema(Map.of(
                "interviewId", uuidProperty("Interview UUID")
            ), List.of("interviewId")),
            true,
            false
        ));

        tools.put(CopilotToolNames.CREATE_APPLICATION, new ToolDefinition(
            CopilotToolNames.CREATE_APPLICATION,
            "Create a job application.",
            objectSchema(Map.of(
                "companyName", stringProperty("Company"),
                "jobTitle", stringProperty("Job title"),
                "source", enumProperty(List.of(
                    "LINKEDIN", "REFERRAL", "COMPANY_WEBSITE", "INDEED", "NAUKRI", "WELLFOUND", "INSTAHYRE", "OTHER"
                )),
                "location", stringProperty("Location"),
                "jobUrl", stringProperty("Job URL"),
                "status", enumProperty(List.of(
                    "WISHLIST", "APPLIED", "ASSESSMENT", "INTERVIEW", "OFFERED", "HIRED", "REJECTED", "WITHDRAWN"
                )),
                "applicationDate", stringProperty("YYYY-MM-DD"),
                "notes", stringProperty("Notes"),
                "resumeId", uuidProperty("Resume UUID")
            ), List.of("companyName", "jobTitle", "source")),
            false,
            true
        ));

        tools.put(CopilotToolNames.UPDATE_APPLICATION_STATUS, new ToolDefinition(
            CopilotToolNames.UPDATE_APPLICATION_STATUS,
            "Update application status. Resolve applicationId via search_applications first.",
            objectSchema(Map.of(
                "applicationId", uuidProperty("Application UUID"),
                "status", enumProperty(List.of(
                    "WISHLIST", "APPLIED", "ASSESSMENT", "INTERVIEW", "OFFERED", "HIRED", "REJECTED", "WITHDRAWN"
                ))
            ), List.of("applicationId", "status")),
            false,
            true
        ));

        tools.put(CopilotToolNames.UPSERT_OFFER, new ToolDefinition(
            CopilotToolNames.UPSERT_OFFER,
            "Create or update an offer.",
            objectSchema(Map.of(
                "applicationId", uuidProperty("Application UUID"),
                "baseSalary", numberProperty("Base salary"),
                "joiningBonus", numberProperty("Joining bonus"),
                "annualBonus", numberProperty("Annual bonus"),
                "stockValue", numberProperty("Stock value"),
                "currency", stringProperty("Currency code"),
                "joiningDate", stringProperty("YYYY-MM-DD"),
                "offerStatus", enumProperty(List.of("PENDING", "ACCEPTED", "REJECTED", "NEGOTIATING", "EXPIRED")),
                "notes", stringProperty("Notes")
            ), List.of("applicationId", "currency")),
            false,
            true
        ));

        tools.put(CopilotToolNames.SCHEDULE_INTERVIEW, new ToolDefinition(
            CopilotToolNames.SCHEDULE_INTERVIEW,
            "Schedule an interview round. Omit unknown fields; the system will ask the user.",
            objectSchema(Map.of(
                "applicationId", uuidProperty("Application UUID"),
                "roundType", enumProperty(List.of(
                    "PHONE_SCREEN", "TECHNICAL", "SYSTEM_DESIGN", "BEHAVIORAL", "HIRING_MANAGER", "HR", "ONSITE"
                )),
                "title", stringProperty("Title"),
                "mode", enumProperty(List.of("REMOTE", "ONSITE", "PHONE")),
                "scheduledAt", stringProperty("Local datetime YYYY-MM-DDTHH:mm:ss in user timezone"),
                "durationMinutes", integerProperty("Duration minutes"),
                "meetingLink", stringProperty("Meeting link"),
                "location", stringProperty("Location"),
                "interviewerNames", stringProperty("Interviewers"),
                "notes", stringProperty("Notes")
            ), List.of("applicationId", "roundType", "mode", "scheduledAt")),
            false,
            true,
            List.of()
        ));

        tools.put(CopilotToolNames.UPDATE_INTERVIEW, new ToolDefinition(
            CopilotToolNames.UPDATE_INTERVIEW,
            "Update or reschedule interview details.",
            objectSchema(Map.of(
                "interviewId", uuidProperty("Interview UUID"),
                "roundType", enumProperty(List.of(
                    "PHONE_SCREEN", "TECHNICAL", "SYSTEM_DESIGN", "BEHAVIORAL", "HIRING_MANAGER", "HR", "ONSITE"
                )),
                "title", stringProperty("Title"),
                "mode", enumProperty(List.of("REMOTE", "ONSITE", "PHONE")),
                "scheduledAt", stringProperty("Local datetime YYYY-MM-DDTHH:mm:ss in user timezone"),
                "durationMinutes", integerProperty("Duration minutes"),
                "meetingLink", stringProperty("Meeting link"),
                "location", stringProperty("Location"),
                "interviewerNames", stringProperty("Interviewers"),
                "notes", stringProperty("Notes")
            ), List.of("interviewId")),
            false,
            true
        ));

        tools.put(CopilotToolNames.UPDATE_INTERVIEW_STATUS, new ToolDefinition(
            CopilotToolNames.UPDATE_INTERVIEW_STATUS,
            "Update interview status.",
            objectSchema(Map.of(
                "interviewId", uuidProperty("Interview UUID"),
                "status", enumProperty(List.of("SCHEDULED", "COMPLETED", "CANCELLED", "RESCHEDULED", "NO_SHOW"))
            ), List.of("interviewId", "status")),
            false,
            true
        ));

        tools.put(CopilotToolNames.UPDATE_INTERVIEW_OUTCOME, new ToolDefinition(
            CopilotToolNames.UPDATE_INTERVIEW_OUTCOME,
            "Set interview outcome.",
            objectSchema(Map.of(
                "interviewId", uuidProperty("Interview UUID"),
                "outcome", enumProperty(List.of("PENDING", "PASSED", "FAILED", "PENDING_DECISION"))
            ), List.of("interviewId", "outcome")),
            false,
            true
        ));

        tools.put(CopilotToolNames.DELETE_INTERVIEW, new ToolDefinition(
            CopilotToolNames.DELETE_INTERVIEW,
            "Delete a scheduled interview.",
            objectSchema(Map.of(
                "interviewId", uuidProperty("Interview UUID")
            ), List.of("interviewId")),
            false,
            true
        ));

        tools.put(CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE, new ToolDefinition(
            CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE,
            "Save interview retrospective notes.",
            objectSchema(Map.of(
                "interviewId", uuidProperty("Interview UUID"),
                "whatWentWell", stringProperty("What went well"),
                "whatToImprove", stringProperty("What to improve"),
                "questionsAsked", stringProperty("Questions asked"),
                "selfRating", integerProperty("Self rating 1-5"),
                "followUpActions", stringProperty("Follow-up actions")
            ), List.of("interviewId")),
            false,
            true
        ));

        tools.put(CopilotToolNames.UPDATE_RESUME, new ToolDefinition(
            CopilotToolNames.UPDATE_RESUME,
            "Update resume label or notes.",
            objectSchema(Map.of(
                "resumeId", uuidProperty("Resume UUID"),
                "label", stringProperty("Label"),
                "notes", stringProperty("Notes"),
                "primary", booleanProperty("Primary flag")
            ), List.of("resumeId")),
            false,
            true
        ));

        tools.put(CopilotToolNames.SET_PRIMARY_RESUME, new ToolDefinition(
            CopilotToolNames.SET_PRIMARY_RESUME,
            "Set primary resume.",
            objectSchema(Map.of(
                "resumeId", uuidProperty("Resume UUID")
            ), List.of("resumeId")),
            false,
            true
        ));

        tools.put(CopilotToolNames.UPDATE_CANDIDATE_PROFILE, new ToolDefinition(
            CopilotToolNames.UPDATE_CANDIDATE_PROFILE,
            "Update candidate profile.",
            objectSchema(Map.of(
                "targetRoles", stringProperty("Target roles"),
                "targetSalaryMin", numberProperty("Min salary"),
                "targetSalaryMax", numberProperty("Max salary"),
                "skills", arrayProperty()
            ), List.of()),
            false,
            true
        ));

        return tools;
    }

    private static Map<String, Object> objectSchema(Map<String, Map<String, Object>> properties, List<String> required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        return schema;
    }

    private static Map<String, Object> stringProperty(String description) {
        return Map.of("type", "string", "description", description);
    }

    private static Map<String, Object> integerProperty(String description) {
        return Map.of("type", "integer", "description", description);
    }

    private static Map<String, Object> numberProperty(String description) {
        return Map.of("type", "number", "description", description);
    }

    private static Map<String, Object> booleanProperty(String description) {
        return Map.of("type", "boolean", "description", description);
    }

    private static Map<String, Object> uuidProperty(String description) {
        return Map.of("type", "string", "format", "uuid", "description", description);
    }

    private static Map<String, Object> enumProperty(List<String> values) {
        return Map.of("type", "string", "enum", values);
    }

    private static Map<String, Object> arrayProperty() {
        return Map.of(
            "type", "array",
            "description", "Skills",
            "items", Map.of("type", "string")
        );
    }
}
