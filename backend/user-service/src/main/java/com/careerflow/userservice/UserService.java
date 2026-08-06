package com.careerflow.userservice;

import com.careerflow.common.exception.ResourceNotFoundException;
import com.careerflow.common.security.SecurityConstants;
import com.careerflow.userservice.adapters.out.persistence.CandidateProfileRepository;
import com.careerflow.userservice.adapters.out.persistence.UserRepository;
import com.careerflow.userservice.domain.CandidateProfile;
import com.careerflow.userservice.domain.User;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final UserProvisioner userProvisioner;

    public UserService(
            UserRepository userRepository,
            CandidateProfileRepository candidateProfileRepository,
            UserProvisioner userProvisioner) {
        this.userRepository = userRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.userProvisioner = userProvisioner;
    }

    public User getOrSyncUser(Jwt jwt) {
        String userId = jwt.getSubject();
        Optional<User> existingUser = userRepository.findById(userId);

        if (existingUser.isPresent()) {
            return syncProfileFromJwt(existingUser.get(), jwt);
        }

        try {
            return createUserFromJwt(jwt);
        } catch (DataIntegrityViolationException ex) {
            return userRepository.findById(userId)
                    .map(user -> {
                        ensureCandidateProfile(user.getRole(), user.getId());
                        return syncProfileFromJwt(user, jwt);
                    })
                    .orElseThrow(() -> ex);
        }
    }

    private User createUserFromJwt(Jwt jwt) {
        String userId = jwt.getSubject();
        String email = JwtProfileClaims.email(jwt);
        String firstName = JwtProfileClaims.firstName(jwt);
        String lastName = JwtProfileClaims.lastName(jwt);
        String role = resolveRole(jwt);

        return userProvisioner.provisionUser(
                userId,
                email != null ? email : "",
                firstName,
                lastName,
                role);
    }

    private void ensureCandidateProfile(String role, String userId) {
        if (!"CANDIDATE".equals(role) || candidateProfileRepository.existsById(userId)) {
            return;
        }

        try {
            CandidateProfile profile = new CandidateProfile(userId);
            profile.setUpdatedAt(LocalDateTime.now());
            candidateProfileRepository.save(profile);
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent first login may create the profile in another request.
        }
    }

    private User syncProfileFromJwt(User user, Jwt jwt) {
        boolean changed = false;

        String email = JwtProfileClaims.email(jwt);
        if (isBlank(user.getEmail()) && email != null) {
            user.setEmail(email);
            changed = true;
        }

        String firstName = JwtProfileClaims.firstName(jwt);
        if (isBlank(user.getFirstName()) && firstName != null) {
            user.setFirstName(firstName);
            changed = true;
        }

        String lastName = JwtProfileClaims.lastName(jwt);
        if (isBlank(user.getLastName()) && lastName != null) {
            user.setLastName(lastName);
            changed = true;
        }

        return changed ? userRepository.save(user) : user;
    }

    private static String resolveRole(Jwt jwt) {
        Map<String, Object> metadata = jwt.getClaim(SecurityConstants.METADATA_CLAIM);
        if (metadata != null) {
            Object roleClaim = metadata.get(SecurityConstants.ROLE_CLAIM);
            if (roleClaim instanceof String roleValue && "ADMIN".equals(roleValue)) {
                return "ADMIN";
            }
        }
        return "CANDIDATE";
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public Optional<CandidateProfile> getCandidateProfile(String userId) {
        return candidateProfileRepository.findById(userId);
    }

    public CandidateProfile updateCandidateProfile(String userId, String targetRoles, Double targetSalaryMin, Double targetSalaryMax, List<String> skills) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        CandidateProfile profile = candidateProfileRepository.findById(userId)
                .orElseGet(() -> new CandidateProfile(user.getId()));

        profile.setTargetRoles(targetRoles);
        profile.setTargetSalaryMin(targetSalaryMin);
        profile.setTargetSalaryMax(targetSalaryMax);
        profile.setSkills(skills == null ? new ArrayList<>() : new ArrayList<>(skills));
        profile.setUpdatedAt(LocalDateTime.now());

        return candidateProfileRepository.save(profile);
    }
}
