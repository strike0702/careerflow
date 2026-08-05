package com.careerflow.copilotservice.tools.routing;

import com.careerflow.copilotservice.shared.constants.CopilotToolNames;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ToolIntentCatalog {

    private static final Map<String, List<String>> INTENTS = buildIntents();
    private static final Map<String, ToolDomain> TOOL_DOMAINS = buildDomains();
    private static final Map<ToolDomain, Set<String>> DOMAIN_TOOLS = buildDomainTools();

    private ToolIntentCatalog() {
    }

    public static List<String> intentsFor(String toolName) {
        return INTENTS.getOrDefault(toolName, List.of(toolName.replace('_', ' ')));
    }

    public static ToolDomain domainFor(String toolName) {
        return TOOL_DOMAINS.getOrDefault(toolName, ToolDomain.APPLICATIONS);
    }

    public static Set<String> toolsForDomain(ToolDomain domain) {
        return DOMAIN_TOOLS.getOrDefault(domain, Set.of());
    }

    public static Map<String, List<String>> allIntents() {
        return INTENTS;
    }

    private static Map<String, List<String>> buildIntents() {
        Map<String, List<String>> intents = new HashMap<>();
        intents.put(CopilotToolNames.SEARCH_APPLICATIONS, List.of(
            "show my applications", "find google application", "list jobs I applied to", "search by company"
        ));
        intents.put(CopilotToolNames.GET_APPLICATION, List.of(
            "application details", "show application status and offer", "open this job application"
        ));
        intents.put(CopilotToolNames.GET_DASHBOARD_METRICS, List.of(
            "dashboard metrics", "pipeline summary", "how is my job search going"
        ));
        intents.put(CopilotToolNames.GET_ACTIVITY_TIMELINE, List.of(
            "recent activity", "what changed recently", "activity timeline"
        ));
        intents.put(CopilotToolNames.GET_CANDIDATE_PROFILE, List.of(
            "my profile", "target roles and skills", "show career preferences"
        ));
        intents.put(CopilotToolNames.GET_CURRENT_USER, List.of(
            "my account", "who am I logged in as", "current user info"
        ));
        intents.put(CopilotToolNames.LIST_RESUMES, List.of(
            "list my resumes", "show resume versions", "which resumes do I have"
        ));
        intents.put(CopilotToolNames.GET_RESUME, List.of(
            "show resume details", "open resume version", "get resume by id"
        ));
        intents.put(CopilotToolNames.UPDATE_RESUME, List.of(
            "rename resume", "update resume notes", "edit resume label"
        ));
        intents.put(CopilotToolNames.SET_PRIMARY_RESUME, List.of(
            "set primary resume", "make this my default resume"
        ));
        intents.put(CopilotToolNames.LIST_INTERVIEWS, List.of(
            "upcoming interviews", "show scheduled interviews", "interview list"
        ));
        intents.put(CopilotToolNames.GET_INTERVIEW, List.of(
            "interview details", "show interview info", "when is my interview"
        ));
        intents.put(CopilotToolNames.GET_INTERVIEW_STATS, List.of(
            "interview stats", "how many interviews", "interview dashboard numbers"
        ));
        intents.put(CopilotToolNames.GET_INTERVIEW_RETROSPECTIVE, List.of(
            "show interview retrospective", "interview debrief notes", "what did I write after interview"
        ));
        intents.put(CopilotToolNames.CREATE_APPLICATION, List.of(
            "add new application", "track a new job", "create application for company"
        ));
        intents.put(CopilotToolNames.UPDATE_APPLICATION_STATUS, List.of(
            "change application status", "move to interview stage", "mark as rejected"
        ));
        intents.put(CopilotToolNames.UPSERT_OFFER, List.of(
            "add offer details", "update salary offer", "record compensation package"
        ));
        intents.put(CopilotToolNames.SCHEDULE_INTERVIEW, List.of(
            "schedule interview", "book interview round", "set up technical interview"
        ));
        intents.put(CopilotToolNames.UPDATE_INTERVIEW, List.of(
            "reschedule interview", "move interview to tuesday", "update interview time"
        ));
        intents.put(CopilotToolNames.UPDATE_INTERVIEW_STATUS, List.of(
            "mark interview completed", "cancel interview", "interview no show"
        ));
        intents.put(CopilotToolNames.UPDATE_INTERVIEW_OUTCOME, List.of(
            "interview passed", "set interview outcome", "mark interview as failed"
        ));
        intents.put(CopilotToolNames.DELETE_INTERVIEW, List.of(
            "delete interview", "remove scheduled interview", "cancel and delete interview"
        ));
        intents.put(CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE, List.of(
            "write interview retrospective", "save debrief notes", "record what went well"
        ));
        intents.put(CopilotToolNames.UPDATE_CANDIDATE_PROFILE, List.of(
            "update my profile", "change target salary", "add skills to profile"
        ));
        return Map.copyOf(intents);
    }

    private static Map<String, ToolDomain> buildDomains() {
        Map<String, ToolDomain> domains = new HashMap<>();
        domains.put(CopilotToolNames.SEARCH_APPLICATIONS, ToolDomain.APPLICATIONS);
        domains.put(CopilotToolNames.GET_APPLICATION, ToolDomain.APPLICATIONS);
        domains.put(CopilotToolNames.CREATE_APPLICATION, ToolDomain.APPLICATIONS);
        domains.put(CopilotToolNames.UPDATE_APPLICATION_STATUS, ToolDomain.APPLICATIONS);
        domains.put(CopilotToolNames.UPSERT_OFFER, ToolDomain.APPLICATIONS);
        domains.put(CopilotToolNames.GET_ACTIVITY_TIMELINE, ToolDomain.APPLICATIONS);
        domains.put(CopilotToolNames.GET_DASHBOARD_METRICS, ToolDomain.DASHBOARD);
        domains.put(CopilotToolNames.LIST_INTERVIEWS, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.GET_INTERVIEW, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.GET_INTERVIEW_STATS, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.GET_INTERVIEW_RETROSPECTIVE, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.SCHEDULE_INTERVIEW, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.UPDATE_INTERVIEW, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.UPDATE_INTERVIEW_STATUS, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.UPDATE_INTERVIEW_OUTCOME, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.DELETE_INTERVIEW, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE, ToolDomain.INTERVIEWS);
        domains.put(CopilotToolNames.LIST_RESUMES, ToolDomain.RESUMES);
        domains.put(CopilotToolNames.GET_RESUME, ToolDomain.RESUMES);
        domains.put(CopilotToolNames.UPDATE_RESUME, ToolDomain.RESUMES);
        domains.put(CopilotToolNames.SET_PRIMARY_RESUME, ToolDomain.RESUMES);
        domains.put(CopilotToolNames.GET_CANDIDATE_PROFILE, ToolDomain.PROFILE);
        domains.put(CopilotToolNames.UPDATE_CANDIDATE_PROFILE, ToolDomain.PROFILE);
        domains.put(CopilotToolNames.GET_CURRENT_USER, ToolDomain.PROFILE);
        return Map.copyOf(domains);
    }

    private static Map<ToolDomain, Set<String>> buildDomainTools() {
        Map<ToolDomain, Set<String>> domainTools = new HashMap<>();
        for (Map.Entry<String, ToolDomain> entry : buildDomains().entrySet()) {
            domainTools.computeIfAbsent(entry.getValue(), ignored -> new java.util.LinkedHashSet<>())
                .add(entry.getKey());
        }
        for (ToolDomain domain : domainTools.keySet()) {
            domainTools.put(domain, Set.copyOf(domainTools.get(domain)));
        }
        return Map.copyOf(domainTools);
    }
}
