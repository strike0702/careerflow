package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.agent.temporal.TemporalSlotBinding;
import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import com.careerflow.copilotservice.tools.ToolRegistry;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class SlotCatalog {

    private final Map<String, List<SlotSpec>> specsByTool;
    private final Map<String, List<TemporalSlotBinding>> temporalBindingsByTool;

    public SlotCatalog(ToolRegistry toolRegistry) {
        this.specsByTool = buildCatalog();
        this.temporalBindingsByTool = buildTemporalBindings();
        validateCoverage(toolRegistry);
    }

    public List<SlotSpec> specsFor(String toolName) {
        return specsByTool.getOrDefault(toolName, List.of());
    }

    public List<TemporalSlotBinding> temporalBindings(String toolName) {
        return temporalBindingsByTool.getOrDefault(toolName, List.of());
    }

    public Optional<SlotSpec> findSpec(String toolName, String slotName) {
        return specsFor(toolName).stream()
            .filter(spec -> spec.name().equals(slotName))
            .findFirst();
    }

    private void validateCoverage(ToolRegistry toolRegistry) {
        for (String toolName : CopilotToolNames.MUTATING_TOOLS) {
            if (!specsByTool.containsKey(toolName)) {
                throw new IllegalStateException("Missing slot specs for mutating tool: " + toolName);
            }
        }
    }

    private static Map<String, List<SlotSpec>> buildCatalog() {
        Map<String, List<SlotSpec>> catalog = new LinkedHashMap<>();

        catalog.put(CopilotToolNames.CREATE_APPLICATION, List.of(
            SlotSpec.of("companyName", SlotKind.TEXT, true,
                "Which company is this for?"),
            SlotSpec.of("jobTitle", SlotKind.TEXT, true,
                "What is the job title?"),
            SlotSpec.enumSlot("source",
                List.of("LINKEDIN", "REFERRAL", "COMPANY_WEBSITE", "INDEED", "NAUKRI", "WELLFOUND", "INSTAHYRE", "OTHER"),
                Map.of("linkedin", "LINKEDIN", "referral", "REFERRAL"),
                "Where did you find this role (LinkedIn, referral, company website, etc.)?"),
            SlotSpec.of("applicationDate", SlotKind.DATE, false,
                "What is the application date?")
        ));

        catalog.put(CopilotToolNames.UPDATE_APPLICATION_STATUS, List.of(
            SlotSpec.uuidRef("applicationId", CopilotToolNames.SEARCH_APPLICATIONS,
                "Which application should I use? Share the company name if you're not sure of the ID."),
            SlotSpec.enumSlot("status",
                List.of("WISHLIST", "APPLIED", "ASSESSMENT", "INTERVIEW", "OFFERED", "HIRED", "REJECTED", "WITHDRAWN"),
                Map.of("interview", "INTERVIEW", "interviewing", "INTERVIEW", "applied", "APPLIED", "offered", "OFFERED"),
                "What status should I set?")
        ));

        catalog.put(CopilotToolNames.UPSERT_OFFER, List.of(
            SlotSpec.uuidRef("applicationId", CopilotToolNames.SEARCH_APPLICATIONS,
                "Which application should I use? Share the company name if you're not sure of the ID."),
            SlotSpec.of("currency", SlotKind.TEXT, true,
                "Which currency should I use for the offer (for example USD or INR)?"),
            SlotSpec.of("baseSalary", SlotKind.MONEY, false,
                "What is the base salary?"),
            SlotSpec.of("joiningDate", SlotKind.DATE, false,
                "What is the joining date?")
        ));

        Map<String, String> roundSynonyms = Map.ofEntries(
            Map.entry("technical", "TECHNICAL"),
            Map.entry("tech", "TECHNICAL"),
            Map.entry("behavioral", "BEHAVIORAL"),
            Map.entry("phone screen", "PHONE_SCREEN"),
            Map.entry("phone_screen", "PHONE_SCREEN"),
            Map.entry("system design", "SYSTEM_DESIGN"),
            Map.entry("hiring manager", "HIRING_MANAGER"),
            Map.entry("hr", "HR"),
            Map.entry("onsite", "ONSITE")
        );
        Map<String, String> modeSynonyms = Map.of(
            "remote", "REMOTE",
            "video", "REMOTE",
            "video call", "REMOTE",
            "onsite", "ONSITE",
            "in person", "ONSITE",
            "phone", "PHONE"
        );

        catalog.put(CopilotToolNames.SCHEDULE_INTERVIEW, List.of(
            SlotSpec.uuidRef("applicationId", CopilotToolNames.SEARCH_APPLICATIONS,
                "Which application should I use? Share the company name if you're not sure of the ID."),
            SlotSpec.enumSlot("roundType",
                List.of("PHONE_SCREEN", "TECHNICAL", "SYSTEM_DESIGN", "BEHAVIORAL", "HIRING_MANAGER", "HR", "ONSITE"),
                roundSynonyms,
                "What type of interview round is this (for example technical, behavioral, or phone screen)?"),
            SlotSpec.enumSlot("mode",
                List.of("REMOTE", "ONSITE", "PHONE"),
                modeSynonyms,
                "Will this be remote, onsite, or by phone?"),
            SlotSpec.of("scheduledDate", SlotKind.DATE, true,
                "What date should I schedule it for?"),
            SlotSpec.of("scheduledTime", SlotKind.TIME, true,
                "What time should I schedule it for?")
        ));

        catalog.put(CopilotToolNames.UPDATE_INTERVIEW, List.of(
            SlotSpec.uuidRef("interviewId", CopilotToolNames.LIST_INTERVIEWS,
                "Which interview should I update?"),
            SlotSpec.enumSlot("roundType",
                List.of("PHONE_SCREEN", "TECHNICAL", "SYSTEM_DESIGN", "BEHAVIORAL", "HIRING_MANAGER", "HR", "ONSITE"),
                roundSynonyms,
                "What type of interview round is this?"),
            SlotSpec.enumSlot("mode",
                List.of("REMOTE", "ONSITE", "PHONE"),
                modeSynonyms,
                "Will this be remote, onsite, or by phone?"),
            SlotSpec.of("scheduledDate", SlotKind.DATE, false,
                "What date should I reschedule it for?"),
            SlotSpec.of("scheduledTime", SlotKind.TIME, false,
                "What time should I reschedule it for?")
        ));

        catalog.put(CopilotToolNames.UPDATE_INTERVIEW_STATUS, List.of(
            SlotSpec.uuidRef("interviewId", CopilotToolNames.LIST_INTERVIEWS,
                "Which interview should I update?"),
            SlotSpec.enumSlot("status",
                List.of("SCHEDULED", "COMPLETED", "CANCELLED", "RESCHEDULED", "NO_SHOW"),
                Map.of("cancel", "CANCELLED", "cancelled", "CANCELLED"),
                "What status should I set?")
        ));

        catalog.put(CopilotToolNames.UPDATE_INTERVIEW_OUTCOME, List.of(
            SlotSpec.uuidRef("interviewId", CopilotToolNames.LIST_INTERVIEWS,
                "Which interview should I update?"),
            SlotSpec.enumSlot("outcome",
                List.of("PENDING", "PASSED", "FAILED", "PENDING_DECISION"),
                Map.of("passed", "PASSED", "failed", "FAILED"),
                "What outcome should I record (passed, failed, or pending decision)?")
        ));

        catalog.put(CopilotToolNames.DELETE_INTERVIEW, List.of(
            SlotSpec.uuidRef("interviewId", CopilotToolNames.LIST_INTERVIEWS,
                "Which interview should I delete?")
        ));

        catalog.put(CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE, List.of(
            SlotSpec.uuidRef("interviewId", CopilotToolNames.LIST_INTERVIEWS,
                "Which interview should I update?")
        ));

        catalog.put(CopilotToolNames.UPDATE_RESUME, List.of(
            SlotSpec.uuidRef("resumeId", CopilotToolNames.LIST_RESUMES,
                "Which resume should I use?")
        ));

        catalog.put(CopilotToolNames.SET_PRIMARY_RESUME, List.of(
            SlotSpec.uuidRef("resumeId", CopilotToolNames.LIST_RESUMES,
                "Which resume should I use?")
        ));

        catalog.put(CopilotToolNames.UPDATE_CANDIDATE_PROFILE, List.of());

        return Map.copyOf(catalog);
    }

    private static Map<String, List<TemporalSlotBinding>> buildTemporalBindings() {
        Map<String, List<TemporalSlotBinding>> bindings = new LinkedHashMap<>();
        bindings.put(CopilotToolNames.SCHEDULE_INTERVIEW, List.of(
            new TemporalSlotBinding("scheduledAt", "scheduledDate", "scheduledTime")
        ));
        bindings.put(CopilotToolNames.UPDATE_INTERVIEW, List.of(
            new TemporalSlotBinding("scheduledAt", "scheduledDate", "scheduledTime")
        ));
        bindings.put(CopilotToolNames.UPSERT_OFFER, List.of(
            new TemporalSlotBinding("joiningDate", "joiningDate", null)
        ));
        bindings.put(CopilotToolNames.CREATE_APPLICATION, List.of(
            new TemporalSlotBinding("applicationDate", "applicationDate", null)
        ));
        return Map.copyOf(bindings);
    }

    public List<String> missingSlotQuestions(String toolName, List<String> missingSlots) {
        return missingSlots.stream()
            .filter(slot -> !slot.startsWith("_"))
            .map(slot -> findSpec(toolName, slot)
                .map(SlotClarificationFormatter::formatQuestion)
                .orElse("Please provide " + slot.replace('_', ' ') + "."))
            .distinct()
            .toList();
    }
}
