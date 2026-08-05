package com.careerflow.copilotservice.shared.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

@FeignClient(name = "user-service", url = "${careerflow.clients.user-service.url}")
public interface UserClient {

    @GetMapping("/api/v1/users/me/profile")
    Map<String, Object> getProfile();

    @GetMapping("/api/v1/users/me")
    Map<String, Object> getCurrentUser();

    @PutMapping("/api/v1/users/me/profile")
    Map<String, Object> updateProfile(@RequestBody Map<String, Object> request);
}
