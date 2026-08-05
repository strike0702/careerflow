package com.careerflow.copilotservice.conversation.web;

import com.careerflow.copilotservice.conversation.dto.ConversationDetailResponse;
import com.careerflow.copilotservice.conversation.dto.ConversationSummaryResponse;
import com.careerflow.copilotservice.conversation.dto.CreateConversationRequest;
import com.careerflow.copilotservice.conversation.model.Conversation;
import com.careerflow.copilotservice.conversation.service.ConversationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/copilot/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @PostMapping
    public ResponseEntity<ConversationSummaryResponse> createConversation(
        @AuthenticationPrincipal Jwt jwt,
        @RequestBody(required = false) CreateConversationRequest request
    ) {
        String title = request != null ? request.title() : null;
        Conversation conversation = conversationService.createConversation(jwt.getSubject(), title);
        return ResponseEntity.status(HttpStatus.CREATED).body(new ConversationSummaryResponse(
            conversation.getId(),
            conversation.getTitle(),
            conversation.getCreatedAt(),
            conversation.getUpdatedAt()
        ));
    }

    @GetMapping
    public Page<ConversationSummaryResponse> listConversations(
        @AuthenticationPrincipal Jwt jwt,
        @PageableDefault(size = 20) Pageable pageable
    ) {
        return conversationService.listConversations(jwt.getSubject(), pageable);
    }

    @GetMapping("/{id}")
    public ConversationDetailResponse getConversation(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID id
    ) {
        return conversationService.getConversation(jwt.getSubject(), id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteConversation(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID id
    ) {
        conversationService.deleteConversation(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }
}
