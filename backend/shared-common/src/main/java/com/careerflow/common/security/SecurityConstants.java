package com.careerflow.common.security;

public final class SecurityConstants {

    public static final String[] ACTUATOR_PERMIT_PATHS = {
        "/actuator/health",
        "/actuator/health/**",
        "/actuator/info",
        "/actuator/prometheus"
    };

    public static final String REALM_ACCESS_CLAIM = "realm_access";
    public static final String ROLES_CLAIM = "roles";
    public static final String ROLE_PREFIX = "ROLE_";

    private SecurityConstants() {
    }
}
