package com.careerflow.common.security;

public final class SecurityConstants {

    public static final String[] ACTUATOR_PERMIT_PATHS = {
        "/actuator/health",
        "/actuator/health/**",
        "/actuator/info",
        "/actuator/prometheus"
    };

    public static final String METADATA_CLAIM = "metadata";
    public static final String ROLE_CLAIM = "role";
    public static final String ROLE_PREFIX = "ROLE_";

    private SecurityConstants() {
    }
}
