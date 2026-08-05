package com.careerflow.copilotservice.shared.constants;

import java.util.Set;

public final class CopilotToolNames {

    public static final String SEARCH_APPLICATIONS = "search_applications";
    public static final String GET_APPLICATION = "get_application";
    public static final String GET_DASHBOARD_METRICS = "get_dashboard_metrics";
    public static final String GET_ACTIVITY_TIMELINE = "get_activity_timeline";
    public static final String GET_CANDIDATE_PROFILE = "get_candidate_profile";
    public static final String GET_CURRENT_USER = "get_current_user";
    public static final String LIST_RESUMES = "list_resumes";
    public static final String GET_RESUME = "get_resume";
    public static final String UPDATE_RESUME = "update_resume";
    public static final String SET_PRIMARY_RESUME = "set_primary_resume";
    public static final String LIST_INTERVIEWS = "list_interviews";
    public static final String GET_INTERVIEW = "get_interview";
    public static final String GET_INTERVIEW_STATS = "get_interview_stats";
    public static final String GET_INTERVIEW_RETROSPECTIVE = "get_interview_retrospective";
    public static final String CREATE_APPLICATION = "create_application";
    public static final String UPDATE_APPLICATION_STATUS = "update_application_status";
    public static final String UPSERT_OFFER = "upsert_offer";
    public static final String SCHEDULE_INTERVIEW = "schedule_interview";
    public static final String UPDATE_INTERVIEW = "update_interview";
    public static final String UPDATE_INTERVIEW_STATUS = "update_interview_status";
    public static final String UPDATE_INTERVIEW_OUTCOME = "update_interview_outcome";
    public static final String DELETE_INTERVIEW = "delete_interview";
    public static final String UPSERT_INTERVIEW_RETROSPECTIVE = "upsert_interview_retrospective";
    public static final String UPDATE_CANDIDATE_PROFILE = "update_candidate_profile";

    public static final Set<String> ALWAYS_ON_CORE = Set.of(
        SEARCH_APPLICATIONS,
        GET_APPLICATION,
        GET_DASHBOARD_METRICS,
        GET_CANDIDATE_PROFILE
    );

    public static final Set<String> MUTATING_TOOLS = Set.of(
        CREATE_APPLICATION,
        UPDATE_APPLICATION_STATUS,
        UPSERT_OFFER,
        SCHEDULE_INTERVIEW,
        UPDATE_INTERVIEW,
        UPDATE_INTERVIEW_STATUS,
        UPDATE_INTERVIEW_OUTCOME,
        DELETE_INTERVIEW,
        UPSERT_INTERVIEW_RETROSPECTIVE,
        UPDATE_RESUME,
        SET_PRIMARY_RESUME,
        UPDATE_CANDIDATE_PROFILE
    );

    private CopilotToolNames() {
    }
}
