package com.careerflow.common.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public final class ClerkRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Map<String, Object> metadata = jwt.getClaim(SecurityConstants.METADATA_CLAIM);
        if (metadata == null) {
            return List.of();
        }
        Object role = metadata.get(SecurityConstants.ROLE_CLAIM);
        if (!(role instanceof String value) || value.isBlank()) {
            return List.of();
        }
        return List.of(new SimpleGrantedAuthority(SecurityConstants.ROLE_PREFIX + value));
    }
}
