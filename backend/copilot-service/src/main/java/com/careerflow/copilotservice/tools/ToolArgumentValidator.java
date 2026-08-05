package com.careerflow.copilotservice.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Component
public class ToolArgumentValidator {

    private static final String REQUIRED_KEYWORD = "required";

    private final ObjectMapper objectMapper;
    private final JsonSchemaFactory schemaFactory;
    private final ConcurrentHashMap<String, JsonSchema> schemaCache = new ConcurrentHashMap<>();

    public ToolArgumentValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.schemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
    }

    public void validate(ToolDefinition definition, Map<String, Object> arguments) {
        JsonSchema schema = schemaFor(definition);
        Set<ValidationMessage> errors = schema.validate(objectMapper.valueToTree(normalizeArguments(arguments)));
        if (!errors.isEmpty()) {
            String detail = errors.stream()
                .map(ValidationMessage::getMessage)
                .collect(Collectors.joining("; "));
            throw new IllegalArgumentException("Invalid tool arguments for " + definition.name() + ": " + detail);
        }
    }

    public List<String> collectMissingRequired(ToolDefinition definition, Map<String, Object> arguments) {
        JsonSchema schema = schemaFor(definition);
        Set<ValidationMessage> errors = schema.validate(objectMapper.valueToTree(normalizeArguments(arguments)));
        Set<String> missing = new LinkedHashSet<>();
        for (ValidationMessage error : errors) {
            if (REQUIRED_KEYWORD.equals(error.getType())) {
                missing.add(extractPropertyName(error));
            }
        }
        return List.copyOf(missing);
    }

    private JsonSchema schemaFor(ToolDefinition definition) {
        return schemaCache.computeIfAbsent(
            definition.name(),
            ignored -> schemaFactory.getSchema(objectMapper.valueToTree(definition.parametersSchema()))
        );
    }

    private Map<String, Object> normalizeArguments(Map<String, Object> arguments) {
        return ToolArgumentSanitizer.stripNullAndBlank(arguments == null ? Map.of() : arguments);
    }

    private String extractPropertyName(ValidationMessage error) {
        Object[] arguments = error.getArguments();
        if (arguments != null && arguments.length > 0) {
            return String.valueOf(arguments[0]);
        }
        String property = error.getProperty();
        if (property != null && !property.isBlank()) {
            return property.startsWith("$.") ? property.substring(2) : property;
        }
        return "unknown";
    }
}
