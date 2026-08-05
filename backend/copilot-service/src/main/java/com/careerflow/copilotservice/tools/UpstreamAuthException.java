package com.careerflow.copilotservice.tools;

/**
 * Raised when a downstream CareerFlow service rejects the forwarded user token.
 * The agent loop must stop immediately — retrying will not succeed without re-auth.
 */
public class UpstreamAuthException extends RuntimeException {

    private final String toolName;
    private final int status;

    public UpstreamAuthException(String toolName, int status) {
        super("Upstream service returned HTTP " + status + " for tool " + toolName);
        this.toolName = toolName;
        this.status = status;
    }

    public String toolName() {
        return toolName;
    }

    public int status() {
        return status;
    }

    public String toToolResultJson() {
        return "{\"error\":\"Upstream service error\",\"status\":" + status + "}";
    }

    public String userMessage() {
        if (status == 401) {
            return "Your session could not be authorized to access CareerFlow data. Please sign out and sign in again.";
        }
        return "You do not have permission to access the requested CareerFlow data.";
    }
}
