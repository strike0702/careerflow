package com.careerflow.userservice;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;

class JwtProfileClaimsTest {

    @Test
    void resolvesClerkClaimNames() {
        Jwt jwt = Jwt.withTokenValue("token")
            .header("alg", "none")
            .subject("user-a")
            .claim("email", "user@careerflow.com")
            .claim("first_name", "Ada")
            .claim("last_name", "Lovelace")
            .build();

        assertThat(JwtProfileClaims.email(jwt)).isEqualTo("user@careerflow.com");
        assertThat(JwtProfileClaims.firstName(jwt)).isEqualTo("Ada");
        assertThat(JwtProfileClaims.lastName(jwt)).isEqualTo("Lovelace");
    }

    @Test
    void resolvesOidcClaimNames() {
        Jwt jwt = Jwt.withTokenValue("token")
            .header("alg", "none")
            .subject("user-a")
            .claim("given_name", "Grace")
            .claim("family_name", "Hopper")
            .build();

        assertThat(JwtProfileClaims.firstName(jwt)).isEqualTo("Grace");
        assertThat(JwtProfileClaims.lastName(jwt)).isEqualTo("Hopper");
    }

    @Test
    void parsesFullNameWhenSplitClaimsMissing() {
        Jwt jwt = Jwt.withTokenValue("token")
            .header("alg", "none")
            .subject("user-a")
            .claim("name", "Alan Turing")
            .build();

        assertThat(JwtProfileClaims.firstName(jwt)).isEqualTo("Alan");
        assertThat(JwtProfileClaims.lastName(jwt)).isEqualTo("Turing");
    }
}
