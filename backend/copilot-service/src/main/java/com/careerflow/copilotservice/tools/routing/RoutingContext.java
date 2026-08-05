package com.careerflow.copilotservice.tools.routing;

import java.util.List;
import java.util.Optional;

public record RoutingContext(
    String userMessage,
    List<String> recentUserMessages,
    String lastAssistantMessage,
    List<String> recentToolNames,
    Optional<String> sessionToolName,
    boolean routingEnabled
) {
    public RoutingContext {
        recentUserMessages = recentUserMessages == null ? List.of() : List.copyOf(recentUserMessages);
        recentToolNames = recentToolNames == null ? List.of() : List.copyOf(recentToolNames);
    }

    public String routingText() {
        StringBuilder text = new StringBuilder(userMessage == null ? "" : userMessage);
        for (String message : recentUserMessages) {
            if (message != null && !message.isBlank()) {
                text.append(' ').append(message);
            }
        }
        if (lastAssistantMessage != null && !lastAssistantMessage.isBlank()) {
            text.append(' ').append(lastAssistantMessage);
        }
        return text.toString().trim();
    }
}
