package com.careerflow.copilotservice.shared.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@FeignClient(name = "application-service", url = "${careerflow.clients.application-service.url}")
public interface ApplicationClient {

    @GetMapping("/api/v1/applications")
    Map<String, Object> listApplications(
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String company,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size
    );

    @GetMapping("/api/v1/applications/{id}")
    Map<String, Object> getApplication(@PathVariable UUID id);

    @GetMapping("/api/v1/applications/dashboard")
    Map<String, Object> getDashboard();

    @GetMapping("/api/v1/applications/activities")
    List<Map<String, Object>> getActivities(@RequestParam(defaultValue = "20") int limit);

    @PostMapping("/api/v1/applications")
    Map<String, Object> createApplication(@RequestBody Map<String, Object> request);

    @PatchMapping("/api/v1/applications/{id}/status")
    Map<String, Object> updateStatus(@PathVariable UUID id, @RequestBody Map<String, Object> request);

    @PutMapping("/api/v1/applications/{id}/offer")
    Map<String, Object> upsertOffer(@PathVariable UUID id, @RequestBody Map<String, Object> request);
}
