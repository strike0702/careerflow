package com.careerflow.copilotservice.conversation.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "messages")
@Getter
@Setter
@NoArgsConstructor
public class Message {

    @Id
    private UUID id;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MessageRole role;

    @Column(columnDefinition = "TEXT")
    private String content;

    @Column(name = "tool_name", length = 100)
    private String toolName;

    @Column(name = "tool_call_id", length = 100)
    private String toolCallId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tool_arguments")
    private Map<String, Object> toolArguments;

    @Column(name = "token_count")
    private Integer tokenCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public static Message userMessage(UUID conversationId, String content) {
        Message message = base(conversationId, MessageRole.USER);
        message.setContent(content);
        return message;
    }

    public static Message assistantMessage(UUID conversationId, String content) {
        Message message = base(conversationId, MessageRole.ASSISTANT);
        message.setContent(content);
        return message;
    }

    public static Message toolMessage(UUID conversationId, String toolName, String toolCallId, String content) {
        return toolMessage(conversationId, toolName, toolCallId, content, null);
    }

    public static Message toolMessage(
        UUID conversationId,
        String toolName,
        String toolCallId,
        String content,
        Map<String, Object> toolArguments
    ) {
        Message message = base(conversationId, MessageRole.TOOL);
        message.setToolName(toolName);
        message.setToolCallId(toolCallId);
        message.setContent(content);
        message.setToolArguments(toolArguments);
        return message;
    }

    private static Message base(UUID conversationId, MessageRole role) {
        Message message = new Message();
        message.setId(UUID.randomUUID());
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setCreatedAt(Instant.now());
        return message;
    }
}
