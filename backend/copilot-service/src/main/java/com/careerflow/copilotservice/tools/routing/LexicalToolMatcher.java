package com.careerflow.copilotservice.tools.routing;

import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public final class LexicalToolMatcher {

    private static final Map<String, Set<String>> KEYWORD_TO_TOOLS = buildKeywordMap();

    public Map<String, Double> score(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return Map.of();
        }
        String normalized = userMessage.toLowerCase(Locale.ROOT);
        Map<String, Double> scores = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : KEYWORD_TO_TOOLS.entrySet()) {
            if (normalized.contains(entry.getKey())) {
                for (String toolName : entry.getValue()) {
                    scores.merge(toolName, 1.0, Math::max);
                }
            }
        }
        return scores;
    }

    private static Map<String, Set<String>> buildKeywordMap() {
        Map<String, Set<String>> map = new HashMap<>();

        add(map, "application", CopilotToolNames.SEARCH_APPLICATIONS, CopilotToolNames.GET_APPLICATION, CopilotToolNames.CREATE_APPLICATION);
        add(map, "apply", CopilotToolNames.CREATE_APPLICATION, CopilotToolNames.SEARCH_APPLICATIONS);
        add(map, "company", CopilotToolNames.SEARCH_APPLICATIONS, CopilotToolNames.GET_APPLICATION);
        add(map, "job", CopilotToolNames.SEARCH_APPLICATIONS, CopilotToolNames.CREATE_APPLICATION);
        add(map, "status", CopilotToolNames.UPDATE_APPLICATION_STATUS, CopilotToolNames.UPDATE_INTERVIEW_STATUS);
        add(map, "wishlist", CopilotToolNames.SEARCH_APPLICATIONS, CopilotToolNames.UPDATE_APPLICATION_STATUS);
        add(map, "rejected", CopilotToolNames.SEARCH_APPLICATIONS, CopilotToolNames.UPDATE_APPLICATION_STATUS);
        add(map, "offered", CopilotToolNames.SEARCH_APPLICATIONS, CopilotToolNames.UPSERT_OFFER);
        add(map, "offer", CopilotToolNames.UPSERT_OFFER, CopilotToolNames.GET_APPLICATION);
        add(map, "salary", CopilotToolNames.UPSERT_OFFER, CopilotToolNames.UPDATE_CANDIDATE_PROFILE);
        add(map, "comp", CopilotToolNames.UPSERT_OFFER);
        add(map, "package", CopilotToolNames.UPSERT_OFFER);
        add(map, "dashboard", CopilotToolNames.GET_DASHBOARD_METRICS);
        add(map, "metrics", CopilotToolNames.GET_DASHBOARD_METRICS, CopilotToolNames.GET_INTERVIEW_STATS);
        add(map, "activity", CopilotToolNames.GET_ACTIVITY_TIMELINE);
        add(map, "timeline", CopilotToolNames.GET_ACTIVITY_TIMELINE);
        add(map, "interview", CopilotToolNames.LIST_INTERVIEWS, CopilotToolNames.SCHEDULE_INTERVIEW, CopilotToolNames.GET_INTERVIEW);
        add(map, "round", CopilotToolNames.SCHEDULE_INTERVIEW, CopilotToolNames.UPDATE_INTERVIEW, CopilotToolNames.LIST_INTERVIEWS);
        add(map, "schedule", CopilotToolNames.SCHEDULE_INTERVIEW, CopilotToolNames.UPDATE_INTERVIEW);
        add(map, "reschedule", CopilotToolNames.UPDATE_INTERVIEW, CopilotToolNames.LIST_INTERVIEWS);
        add(map, "cancel", CopilotToolNames.UPDATE_INTERVIEW_STATUS, CopilotToolNames.DELETE_INTERVIEW);
        add(map, "delete", CopilotToolNames.DELETE_INTERVIEW);
        add(map, "remove", CopilotToolNames.DELETE_INTERVIEW);
        add(map, "retro", CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE, CopilotToolNames.GET_INTERVIEW_RETROSPECTIVE);
        add(map, "retrospective", CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE, CopilotToolNames.GET_INTERVIEW_RETROSPECTIVE);
        add(map, "debrief", CopilotToolNames.UPSERT_INTERVIEW_RETROSPECTIVE);
        add(map, "outcome", CopilotToolNames.UPDATE_INTERVIEW_OUTCOME);
        add(map, "passed", CopilotToolNames.UPDATE_INTERVIEW_OUTCOME);
        add(map, "failed", CopilotToolNames.UPDATE_INTERVIEW_OUTCOME);
        add(map, "resume", CopilotToolNames.LIST_RESUMES, CopilotToolNames.GET_RESUME, CopilotToolNames.UPDATE_RESUME);
        add(map, "cv", CopilotToolNames.LIST_RESUMES, CopilotToolNames.GET_RESUME);
        add(map, "primary", CopilotToolNames.SET_PRIMARY_RESUME, CopilotToolNames.LIST_RESUMES);
        add(map, "profile", CopilotToolNames.GET_CANDIDATE_PROFILE, CopilotToolNames.UPDATE_CANDIDATE_PROFILE);
        add(map, "skills", CopilotToolNames.UPDATE_CANDIDATE_PROFILE, CopilotToolNames.GET_CANDIDATE_PROFILE);
        add(map, "account", CopilotToolNames.GET_CURRENT_USER);
        add(map, "user", CopilotToolNames.GET_CURRENT_USER);

        return Map.copyOf(map);
    }

    private static void add(Map<String, Set<String>> map, String keyword, String... toolNames) {
        map.computeIfAbsent(keyword, ignored -> new HashSet<>());
        for (String toolName : toolNames) {
            map.get(keyword).add(toolName);
        }
    }
}
