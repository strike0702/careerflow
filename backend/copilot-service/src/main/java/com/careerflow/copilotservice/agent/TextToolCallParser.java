package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.llm.LlmToolCall;
import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import com.careerflow.copilotservice.tools.ApplicationStatusNormalizer;
import com.careerflow.copilotservice.tools.ToolArgumentSanitizer;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fallback parser for providers that embed tool invocations in plain assistant text
 * instead of structured {@code tool_calls} (common with some Gemini responses).
 */
@Component
public class TextToolCallParser {

    private static final Logger log = LoggerFactory.getLogger(TextToolCallParser.class);

    private static final Pattern STANDARD_FUNCTION = Pattern.compile(
        "<function=([^>]+)>(\\{.*?\\})</function>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    private static final Pattern PAREN_FUNCTION = Pattern.compile(
        "<function\\(([^)]+)\\)[^,{]*,?\\s*(\\{.*?\\})\\s*\"?></function>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    /** Groq-style: {@code <function=tool_name {"arg":"value"}</function>} (no {@code >} before JSON). */
    private static final Pattern SPACE_FUNCTION = Pattern.compile(
        "<function=([^>\\s]+)\\s+(\\{.*?\\})\\s*</function>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    /** Groq-style: {@code <function=tool_name={"arg":"value"}</function>}. */
    private static final Pattern EQUALS_JSON_FUNCTION = Pattern.compile(
        "<function=([^={]+)=(\\{.*?\\})\\s*</function>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    private static final Pattern LOOSE_FUNCTION_OPEN = Pattern.compile(
        "<function",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern STRIP_MARKUP = Pattern.compile(
        "<function[^(=][^<]*?</function>|<function=[^<]*?</function>|<function\\([^<]*?</function>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    private static final Pattern UUID_PATTERN = Pattern.compile(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    );

    private final ToolRegistry toolRegistry;
    private final ObjectMapper objectMapper;

    public TextToolCallParser(ToolRegistry toolRegistry, ObjectMapper objectMapper) {
        this.toolRegistry = toolRegistry;
        this.objectMapper = objectMapper;
    }

    public ParseResult parse(String content) {
        if (content == null || content.isBlank()) {
            return new ParseResult(List.of(), content == null ? "" : content);
        }

        List<LlmToolCall> toolCalls = new ArrayList<>();
        parseJsonToolEnvelope(content.trim()).ifPresent(toolCalls::add);
        if (!toolCalls.isEmpty()) {
            return new ParseResult(List.copyOf(toolCalls), "");
        }

        collectToolCalls(STANDARD_FUNCTION, content, toolCalls);
        collectToolCalls(PAREN_FUNCTION, content, toolCalls);
        collectToolCalls(SPACE_FUNCTION, content, toolCalls);
        collectToolCalls(EQUALS_JSON_FUNCTION, content, toolCalls);
        collectLooseFunctionCalls(content, toolCalls);

        String withoutFunctionMarkup = STRIP_MARKUP.matcher(content).replaceAll("");
        List<String> bareJsonMatches = new ArrayList<>();
        collectBareJsonToolCalls(withoutFunctionMarkup, toolCalls, bareJsonMatches);

        String sanitized = withoutFunctionMarkup;
        for (String json : bareJsonMatches) {
            sanitized = sanitized.replace(json, "");
        }
        sanitized = sanitized.trim();
        return new ParseResult(List.copyOf(toolCalls), sanitized);
    }

    private void collectToolCalls(Pattern pattern, String content, List<LlmToolCall> toolCalls) {
        Matcher matcher = pattern.matcher(content);
        while (matcher.find()) {
            String rawName = matcher.group(1).trim();
            String jsonPayload = normalizeJson(matcher.group(2));
            parseToolCall(rawName, jsonPayload).ifPresent(toolCalls::add);
        }
    }

    private void collectLooseFunctionCalls(String content, List<LlmToolCall> toolCalls) {
        Matcher opener = LOOSE_FUNCTION_OPEN.matcher(content);
        while (opener.find()) {
            int blockStart = opener.start();
            int blockEnd = findFunctionBlockEnd(content, blockStart);
            if (blockEnd < 0) {
                continue;
            }

            String block = content.substring(blockStart, blockEnd);
            parseFunctionBlock(block).ifPresent(call -> {
                if (toolCalls.stream().noneMatch(existing -> sameToolCall(existing, call))) {
                    toolCalls.add(call);
                }
            });
            opener.region(blockEnd, content.length());
        }
    }

    private int findFunctionBlockEnd(String content, int blockStart) {
        int closeTag = indexOfIgnoreCase(content, "</function>", blockStart);
        if (closeTag >= 0) {
            return closeTag + "</function>".length();
        }

        int malformedClose = indexOfIgnoreCase(content, "<function>", blockStart + "<function".length());
        if (malformedClose >= 0) {
            return malformedClose + "<function>".length();
        }

        return -1;
    }

    private Optional<LlmToolCall> parseFunctionBlock(String block) {
        String inner = block.trim();
        if (!inner.regionMatches(true, 0, "<function", 0, "<function".length())) {
            return Optional.empty();
        }

        inner = inner.substring("<function".length()).trim();
        inner = inner.replaceFirst("(?i)</function>\\s*$", "");
        inner = inner.replaceFirst("(?i)\"?></function>\\s*$", "");
        inner = inner.replaceFirst("(?i)<function>\\s*$", "");

        int jsonStart = inner.indexOf('{');
        if (jsonStart < 0) {
            return Optional.empty();
        }

        String namePart = inner.substring(0, jsonStart).trim();
        Optional<String> jsonPayload = extractBalancedJson(inner, jsonStart);
        if (jsonPayload.isEmpty()) {
            return Optional.empty();
        }

        return parseToolCall(sanitizeToolNameFromPrefix(namePart), normalizeJson(jsonPayload.get()));
    }

    private static String sanitizeToolNameFromPrefix(String namePart) {
        String name = namePart
            .replaceFirst("^=", "")
            .replaceFirst("^\\(", "")
            .replaceAll("[=,)\\}]+$", "")
            .trim();
        return sanitizeToolName(name);
    }

    private static int indexOfIgnoreCase(String content, String needle, int fromIndex) {
        return content.toLowerCase().indexOf(needle.toLowerCase(), fromIndex);
    }

    private static boolean sameToolCall(LlmToolCall left, LlmToolCall right) {
        return left.name().equals(right.name()) && left.argumentsJson().equals(right.argumentsJson());
    }

    private void collectBareJsonToolCalls(
        String content,
        List<LlmToolCall> toolCalls,
        List<String> matchedJson
    ) {
        int start = 0;
        while (start < content.length()) {
            int open = content.indexOf('{', start);
            if (open < 0) {
                break;
            }

            Optional<String> jsonPayload = extractBalancedJson(content, open);
            if (jsonPayload.isEmpty()) {
                start = open + 1;
                continue;
            }

            String json = jsonPayload.get();
            parseBareStatusUpdate(json).ifPresent(call -> {
                toolCalls.add(call);
                matchedJson.add(json);
            });
            start = open + json.length();
        }
    }

    private Optional<String> extractBalancedJson(String content, int openIndex) {
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;

        for (int index = openIndex; index < content.length(); index++) {
            char current = content.charAt(index);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }

            if (current == '"') {
                inString = true;
                continue;
            }
            if (current == '{') {
                depth++;
            } else if (current == '}') {
                depth--;
                if (depth == 0) {
                    return Optional.of(content.substring(openIndex, index + 1));
                }
            }
        }

        return Optional.empty();
    }

    private Optional<LlmToolCall> parseBareStatusUpdate(String jsonPayload) {
        if (toolRegistry.findByName(CopilotToolNames.UPDATE_APPLICATION_STATUS).isEmpty()) {
            return Optional.empty();
        }

        try {
            Map<String, Object> args = objectMapper.readValue(jsonPayload, new TypeReference<>() {});
            if (!args.containsKey("status")) {
                return Optional.empty();
            }

            String applicationId = extractApplicationId(args);
            if (applicationId == null || !isValidUuid(applicationId)) {
                return Optional.empty();
            }

            Map<String, Object> normalizedArgs = new LinkedHashMap<>();
            normalizedArgs.put("applicationId", applicationId);
            normalizedArgs.put("status", args.get("status"));
            normalizedArgs = ApplicationStatusNormalizer.normalizeArguments(
                CopilotToolNames.UPDATE_APPLICATION_STATUS,
                ToolArgumentSanitizer.stripNullAndBlank(normalizedArgs)
            );
            String argumentsJson = objectMapper.writeValueAsString(normalizedArgs);
            return Optional.of(new LlmToolCall("text-" + UUID.randomUUID(), CopilotToolNames.UPDATE_APPLICATION_STATUS, argumentsJson));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private static String extractApplicationId(Map<String, Object> args) {
        Object applicationId = args.get("applicationId");
        if (applicationId != null && !String.valueOf(applicationId).isBlank()) {
            return String.valueOf(applicationId);
        }

        Object id = args.get("id");
        if (id != null && !String.valueOf(id).isBlank()) {
            return String.valueOf(id);
        }

        return null;
    }

    private static boolean isValidUuid(String candidate) {
        return UUID_PATTERN.matcher(candidate.trim()).matches();
    }

    public String stripFunctionMarkup(String content) {
        if (content == null || content.isBlank()) {
            return content == null ? "" : content;
        }
        return STRIP_MARKUP.matcher(content).replaceAll("").trim();
    }

    private Optional<LlmToolCall> parseToolCall(String rawName, String jsonPayload) {
        String toolName = sanitizeToolName(rawName);
        if (toolRegistry.findByName(toolName).isEmpty()) {
            log.warn("Ignoring text tool call for unknown tool: {}", toolName);
            return Optional.empty();
        }

        try {
            Map<String, Object> args = objectMapper.readValue(jsonPayload, new TypeReference<>() {});
            args = ToolArgumentSanitizer.stripNullAndBlank(args);
            Map<String, Object> normalized = ApplicationStatusNormalizer.normalizeArguments(toolName, args);
            String argumentsJson = objectMapper.writeValueAsString(normalized);
            return Optional.of(new LlmToolCall("text-" + UUID.randomUUID(), toolName, argumentsJson));
        } catch (Exception ex) {
            log.warn("Failed to parse text tool call for {}: {}", toolName, ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<LlmToolCall> parseJsonToolEnvelope(String content) {
        if (!content.startsWith("{")) {
            return Optional.empty();
        }

        try {
            JsonNode root = objectMapper.readTree(content);
            JsonNode nameNode = root.get("name");
            JsonNode argumentsNode = root.get("arguments");
            if (nameNode == null || !nameNode.isTextual() || argumentsNode == null || !argumentsNode.isObject()) {
                return Optional.empty();
            }

            String toolName = nameNode.asText().trim();
            if (toolRegistry.findByName(toolName).isEmpty()) {
                log.warn("Ignoring JSON tool envelope for unknown tool: {}", toolName);
                return Optional.empty();
            }

            Map<String, Object> args = objectMapper.convertValue(argumentsNode, new TypeReference<>() {});
            args = ToolArgumentSanitizer.stripNullAndBlank(args);
            Map<String, Object> normalized = ApplicationStatusNormalizer.normalizeArguments(toolName, args);
            String argumentsJson = objectMapper.writeValueAsString(normalized);
            return Optional.of(new LlmToolCall("text-" + UUID.randomUUID(), toolName, argumentsJson));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private static String sanitizeToolName(String rawName) {
        return rawName
            .replace(")", "")
            .replace("}", "")
            .replace("=", "")
            .trim();
    }

    private static String normalizeJson(String json) {
        String trimmed = json.trim();
        if (trimmed.startsWith(")},")) {
            return trimmed.substring(3).trim();
        }
        if (trimmed.startsWith("},")) {
            return trimmed.substring(2).trim();
        }
        return trimmed;
    }

    public record ParseResult(List<LlmToolCall> toolCalls, String sanitizedContent) {
    }
}
