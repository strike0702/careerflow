package com.careerflow.copilotservice.conversation.web;

import com.careerflow.copilotservice.AbstractIntegrationTest;
import com.careerflow.copilotservice.conversation.dto.CreateConversationRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ConversationSecurityTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/copilot/conversations"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedUserCanCreateConversation() throws Exception {
        mockMvc.perform(post("/api/v1/copilot/conversations")
                .header("Authorization", "Bearer user-a")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isCreated());
    }

    @Test
    void crossUserConversationAccessReturnsNotFound() throws Exception {
        mockMvc.perform(post("/api/v1/copilot/conversations")
                .header("Authorization", "Bearer user-a")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").exists());

        String conversationId = mockMvc.perform(post("/api/v1/copilot/conversations")
                .header("Authorization", "Bearer user-a")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        String id = conversationId.replaceAll("(?s).*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/v1/copilot/conversations/" + id)
                .header("Authorization", "Bearer user-b"))
            .andExpect(status().isNotFound());
    }

    @Test
    void ownerCanDeleteConversation() throws Exception {
        String response = mockMvc.perform(post("/api/v1/copilot/conversations")
                .header("Authorization", "Bearer user-a")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        String id = response.replaceAll("(?s).*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");

        mockMvc.perform(delete("/api/v1/copilot/conversations/" + id)
                .header("Authorization", "Bearer user-a"))
            .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/copilot/conversations/" + id)
                .header("Authorization", "Bearer user-a"))
            .andExpect(status().isNotFound());
    }

    @Test
    void crossUserConversationDeleteReturnsNotFound() throws Exception {
        String response = mockMvc.perform(post("/api/v1/copilot/conversations")
                .header("Authorization", "Bearer user-a")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        String id = response.replaceAll("(?s).*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");

        mockMvc.perform(delete("/api/v1/copilot/conversations/" + id)
                .header("Authorization", "Bearer user-b"))
            .andExpect(status().isNotFound());
    }
}
