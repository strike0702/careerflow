package com.careerflow.copilotservice.shared.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;
import java.util.UUID;

@FeignClient(name = "interview-service", url = "${careerflow.clients.interview-service.url}")
public interface InterviewClient {

    @GetMapping("/api/v1/interviews")
    Map<String, Object> listInterviews(
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size
    );

    @GetMapping("/api/v1/interviews/stats")
    Map<String, Object> getStats();

    @GetMapping("/api/v1/interviews/{id}")
    Map<String, Object> getInterview(@PathVariable("id") UUID id);

    @PostMapping("/api/v1/interviews")
    Map<String, Object> scheduleInterview(@RequestBody Map<String, Object> request);

    @PutMapping("/api/v1/interviews/{id}")
    Map<String, Object> updateInterview(@PathVariable("id") UUID id, @RequestBody Map<String, Object> request);

    @PatchMapping("/api/v1/interviews/{id}/status")
    Map<String, Object> updateInterviewStatus(@PathVariable("id") UUID id, @RequestBody Map<String, Object> request);

    @PatchMapping("/api/v1/interviews/{id}/outcome")
    Map<String, Object> updateInterviewOutcome(@PathVariable("id") UUID id, @RequestBody Map<String, Object> request);

    @DeleteMapping("/api/v1/interviews/{id}")
    void deleteInterview(@PathVariable("id") UUID id);

    @PutMapping("/api/v1/interviews/{id}/retrospective")
    Map<String, Object> upsertRetrospective(@PathVariable("id") UUID id, @RequestBody Map<String, Object> request);

    @GetMapping("/api/v1/interviews/{id}/retrospective")
    Map<String, Object> getRetrospective(@PathVariable("id") UUID id);
}
