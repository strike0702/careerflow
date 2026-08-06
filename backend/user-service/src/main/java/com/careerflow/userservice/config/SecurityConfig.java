package com.careerflow.userservice.config;

import com.careerflow.common.security.ClerkRoleConverter;
import com.careerflow.common.security.SecurityConstants;
import com.careerflow.userservice.webhook.ClerkWebhookProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final ClerkWebhookProperties clerkWebhookProperties;

    public SecurityConfig(ClerkWebhookProperties clerkWebhookProperties) {
        this.clerkWebhookProperties = clerkWebhookProperties;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(SecurityConstants.ACTUATOR_PERMIT_PATHS).permitAll()
                .requestMatchers(clerkWebhookProperties.getWebhook().getPath()).permitAll()
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth -> oauth
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
            );
        return http.build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new ClerkRoleConverter());
        return converter;
    }
}
