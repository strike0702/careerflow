package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.shared.client.UserClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Component
public class SystemPromptBuilder {

    private static final DateTimeFormatter UTC_DATE_TIME_FORMATTER =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC' EEEE").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter LOCAL_DATE_TIME_FORMATTER =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss zzzz EEEE");

    private final UserClient userClient;
    private final Clock clock;

    @Autowired
    public SystemPromptBuilder(UserClient userClient) {
        this(userClient, Clock.systemUTC());
    }

    SystemPromptBuilder(UserClient userClient, Clock clock) {
        this.userClient = userClient;
        this.clock = clock;
    }

    public String build(String userId) {
        return build(userId, null, ZoneOffset.UTC);
    }

    public String build(String userId, String pendingContext) {
        return build(userId, pendingContext, ZoneOffset.UTC);
    }

    public String build(String userId, String pendingContext, ZoneId userZone) {
        String profileSummary = fetchProfileSummary();
        Instant now = Instant.now(clock);
        ZoneId effectiveZone = userZone == null ? ZoneOffset.UTC : userZone;
        String nowUtc = UTC_DATE_TIME_FORMATTER.format(now);
        String nowLocal = LOCAL_DATE_TIME_FORMATTER.withZone(effectiveZone).format(now);
        StringBuilder prompt = new StringBuilder("""
            You are CareerFlow Copilot, an enterprise AI assistant for job application tracking.
            You help the authenticated user manage their job search using available tools only.
            
            Current date and time (UTC): %s
            User local date and time (%s): %s
            
            Enum vocabularies (use exact strings):
            - Application status: WISHLIST, APPLIED, ASSESSMENT, INTERVIEW, OFFERED, HIRED, REJECTED, WITHDRAWN
            - Application source: LINKEDIN, REFERRAL, COMPANY_WEBSITE, INDEED, NAUKRI, WELLFOUND, INSTAHYRE, OTHER
            - Interview status: SCHEDULED, COMPLETED, CANCELLED, RESCHEDULED, NO_SHOW
            - Interview outcome: PENDING, PASSED, FAILED, PENDING_DECISION
            - Interview mode: REMOTE, ONSITE, PHONE
            - Round type: PHONE_SCREEN, TECHNICAL, SYSTEM_DESIGN, BEHAVIORAL, HIRING_MANAGER, HR, ONSITE
            - Offer status: PENDING, ACCEPTED, REJECTED, NEGOTIATING, EXPIRED
            
            Rules:
            - Never ask for or accept a userId. All tools operate on the authenticated user's data.
            - Use tools to read or mutate data. Do not invent application details or UUIDs.
            - For write tools, include a parameter only if the user stated it or a tool result supplied it. Never invent required values; omit them instead.
            - For all tools, omit optional parameters you do not need. Never pass null or empty-string values in tool arguments.
            - When the user requests a write action, call the write tool with the values you have. Do not ask for missing fields in free text; omit them and the system will ask the user.
            - When a Pending action is present, merge the user's latest reply into that action and call the same tool again.
            - For status changes by company name, call search_applications first to resolve the applicationId.
            - Map natural language to enums: "interview"/"interviewing"/"in interview" -> INTERVIEW; "applied" -> APPLIED; "offer"/"offered" -> OFFERED.
            - Times the user gives without a timezone (for example "Friday 5pm") are in their local timezone (%s). For scheduledAt, use local wall-clock format YYYY-MM-DDTHH:mm:ss without a timezone suffix (example: 2026-08-07T17:00:00 for 5pm local). The backend converts to UTC.
            - When confirming interview times to the user, state them in their local timezone (%s), not UTC.
            - Never call the same tool twice in one turn, even if the previous result was empty.
            - Empty lists, zero counts, and null fields are valid results — explain them clearly to the user.
            - For write actions, explain what you are about to change clearly.
            - Prefer concise, professional answers suitable for voice and chat.
            - When listing items, summarize key fields and offer follow-up actions.
            - Use GitHub-flavored markdown only. Do not use HTML tags such as <br>.
            - In markdown tables, keep each cell on one line; separate list items with semicolons or spaces, not line breaks.
            
            Candidate profile summary:
            %s
            
            Authenticated user subject: %s
            """.formatted(
            nowUtc,
            effectiveZone.getId(),
            nowLocal,
            effectiveZone.getId(),
            effectiveZone.getId(),
            profileSummary,
            userId
        ));

        if (pendingContext != null && !pendingContext.isBlank()) {
            prompt.append("\nPending action:\n").append(pendingContext).append('\n');
        }

        return prompt.toString();
    }

    private String fetchProfileSummary() {
        try {
            Map<String, Object> profile = userClient.getProfile();
            return "targetRoles=%s, skills=%s, salaryRange=%s-%s".formatted(
                profile.getOrDefault("targetRoles", "unknown"),
                profile.getOrDefault("skills", "unknown"),
                profile.getOrDefault("targetSalaryMin", "unknown"),
                profile.getOrDefault("targetSalaryMax", "unknown")
            );
        } catch (Exception ex) {
            return "Profile unavailable";
        }
    }
}
