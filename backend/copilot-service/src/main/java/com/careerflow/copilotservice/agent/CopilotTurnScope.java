package com.careerflow.copilotservice.agent;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZoneOffset;

public final class CopilotTurnScope {

    private static final ThreadLocal<ZoneId> USER_ZONE = new ThreadLocal<>();

    private CopilotTurnScope() {
    }

    public static void begin(String timezone) {
        USER_ZONE.set(resolve(timezone));
    }

    public static ZoneId userZone() {
        ZoneId zone = USER_ZONE.get();
        return zone != null ? zone : ZoneOffset.UTC;
    }

    public static void end() {
        USER_ZONE.remove();
    }

    static ZoneId resolve(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(timezone.trim());
        } catch (DateTimeException ex) {
            return ZoneOffset.UTC;
        }
    }
}
