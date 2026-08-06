package com.careerflow.userservice;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Resolves profile fields from Clerk session JWTs.
 * Clerk uses custom session claims; we accept Clerk shortcode names and OIDC fallbacks.
 */
final class JwtProfileClaims {

    private JwtProfileClaims() {
    }

    static String email(Jwt jwt) {
        return firstNonBlank(
                jwt.getClaimAsString("email"),
                stringClaim(jwt, "primary_email_address")
        );
    }

    static String firstName(Jwt jwt) {
        String direct = firstNonBlank(
                jwt.getClaimAsString("given_name"),
                jwt.getClaimAsString("first_name")
        );
        if (direct != null) {
            return direct;
        }
        return firstToken(jwt.getClaimAsString("name"));
    }

    static String lastName(Jwt jwt) {
        String direct = firstNonBlank(
                jwt.getClaimAsString("family_name"),
                jwt.getClaimAsString("last_name")
        );
        if (direct != null) {
            return direct;
        }
        return remainingTokens(jwt.getClaimAsString("name"));
    }

    private static String stringClaim(Jwt jwt, String claim) {
        Object value = jwt.getClaim(claim);
        if (value instanceof String text && !text.isBlank()) {
            return text.trim();
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static String firstToken(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        String[] parts = fullName.trim().split("\\s+");
        return parts.length > 0 ? parts[0] : null;
    }

    private static String remainingTokens(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length < 2) {
            return null;
        }
        return String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length));
    }
}
