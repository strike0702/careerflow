package com.careerflow.userservice;

import com.careerflow.userservice.adapters.out.persistence.CandidateProfileRepository;
import com.careerflow.userservice.adapters.out.persistence.UserRepository;
import com.careerflow.userservice.domain.CandidateProfile;
import com.careerflow.userservice.domain.User;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class UserProvisioner {

    private final UserRepository userRepository;
    private final CandidateProfileRepository candidateProfileRepository;

    public UserProvisioner(UserRepository userRepository, CandidateProfileRepository candidateProfileRepository) {
        this.userRepository = userRepository;
        this.candidateProfileRepository = candidateProfileRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public User provisionUser(String userId, String email, String firstName, String lastName, String role) {
        User newUser = new User(userId, email, firstName, lastName, role);
        newUser = userRepository.save(newUser);
        ensureCandidateProfile(role, userId);
        return newUser;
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
}
