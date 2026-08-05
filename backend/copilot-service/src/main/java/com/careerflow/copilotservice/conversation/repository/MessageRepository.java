package com.careerflow.copilotservice.conversation.repository;

import com.careerflow.copilotservice.conversation.model.Message;
import com.careerflow.copilotservice.conversation.model.MessageRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);

    long countByConversationIdAndRole(UUID conversationId, MessageRole role);

    void deleteByConversationId(UUID conversationId);
}
