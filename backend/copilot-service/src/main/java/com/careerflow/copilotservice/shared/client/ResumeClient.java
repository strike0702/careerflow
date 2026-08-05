package com.careerflow.copilotservice.shared.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@FeignClient(name = "resume-service", url = "${careerflow.clients.resume-service.url}")
public interface ResumeClient {

    @GetMapping("/api/v1/resumes")
    List<Map<String, Object>> listResumes();

    @GetMapping("/api/v1/resumes/{id}")
    Map<String, Object> getResume(@PathVariable("id") UUID id);

    @PutMapping("/api/v1/resumes/{id}")
    Map<String, Object> updateResume(@PathVariable("id") UUID id, @RequestBody Map<String, Object> request);

    @PutMapping("/api/v1/resumes/{id}/primary")
    Map<String, Object> setPrimaryResume(@PathVariable("id") UUID id);
}
