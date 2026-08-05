package com.careerflow.copilotservice.conversation.service;

import com.careerflow.copilotservice.conversation.dto.ConversationDetailResponse;
import com.careerflow.copilotservice.conversation.dto.ConversationSummaryResponse;
import com.careerflow.copilotservice.conversation.dto.MessageResponse;
import com.careerflow.copilotservice.conversation.model.Conversation;
import com.careerflow.copilotservice.conversation.model.Message;
import com.careerflow.copilotservice.conversation.model.MessageRole;
import com.careerflow.copilotservice.conversation.repository.ConversationRepository;
import com.careerflow.copilotservice.conversation.repository.MessageRepository;
import com.careerflow.common.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    public ConversationService(
        ConversationRepository conversationRepository,
        MessageRepository messageRepository
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
    }

    @Transactional
    public Conversation createConversation(String userId, String title) {
        String effectiveTitle = title == null || title.isBlank() ? "New conversation" : title.trim();
        return conversationRepository.save(new Conversation(userId, effectiveTitle));
    }

    @Transactional(readOnly = true)
    public Page<ConversationSummaryResponse> listConversations(String userId, Pageable pageable) {
        return conversationRepository.findByUserIdOrderByUpdatedAtDesc(userId, pageable)
            .map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public ConversationDetailResponse getConversation(String userId, UUID conversationId) {
        Conversation conversation = getOwnedConversation(userId, conversationId);
        List<MessageResponse> messages = messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId)
            .stream()
            .map(this::toMessageResponse)
            .toList();
        return new ConversationDetailResponse(
            conversation.getId(),
            conversation.getTitle(),
            conversation.getCreatedAt(),
            conversation.getUpdatedAt(),
            messages
        );
    }

    @Transactional(readOnly = true)
    public Conversation getOwnedConversation(String userId, UUID conversationId) {
        return conversationRepository.findByIdAndUserId(conversationId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
    }

    @Transactional(readOnly = true)
    public List<Message> getMessages(UUID conversationId) {
        return messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId);
    }

    @Transactional
    public Message saveUserMessage(UUID conversationId, String content) {
        return messageRepository.save(Message.userMessage(conversationId, content));
    }

    @Transactional
    public Message saveAssistantMessage(UUID conversationId, String content) {
        return messageRepository.save(Message.assistantMessage(conversationId, content));
    }

    @Transactional
    public Message saveToolMessage(UUID conversationId, String toolName, String toolCallId, String content) {
        return saveToolMessage(conversationId, toolName, toolCallId, content, null);
    }

    @Transactional
    public Message saveToolMessage(
        UUID conversationId,
        String toolName,
        String toolCallId,
        String content,
        Map<String, Object> toolArguments
    ) {
        return messageRepository.save(
            Message.toolMessage(conversationId, toolName, toolCallId, content, toolArguments)
        );
    }

    @Transactional
    public void touchConversation(Conversation conversation) {
        conversation.setUpdatedAt(Instant.now());
        conversationRepository.save(conversation);
    }

    @Transactional(readOnly = true)
    public boolean hasUserMessages(UUID conversationId) {
        return messageRepository.countByConversationIdAndRole(conversationId, MessageRole.USER) > 0;
    }

    @Transactional
    public void updateTitleFromFirstMessage(Conversation conversation, String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return;
        }
        String title = userMessage.length() > 60 ? userMessage.substring(0, 57) + "..." : userMessage;
        conversation.setTitle(title);
        conversationRepository.save(conversation);
    }

    @Transactional
    public void deleteConversation(String userId, UUID conversationId) {
        getOwnedConversation(userId, conversationId);
        messageRepository.deleteByConversationId(conversationId);
        conversationRepository.deleteById(conversationId);
    }

    private ConversationSummaryResponse toSummary(Conversation conversation) {
        return new ConversationSummaryResponse(
            conversation.getId(),
            conversation.getTitle(),
            conversation.getCreatedAt(),
            conversation.getUpdatedAt()
        );
    }

    private MessageResponse toMessageResponse(Message message) {
        return new MessageResponse(
            message.getId(),
            message.getRole(),
            message.getContent(),
            message.getToolName(),
            message.getToolCallId(),
            message.getToolArguments(),
            message.getCreatedAt()
        );
    }
}
