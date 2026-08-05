package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextToolCallParserTest {

    private TextToolCallParser parser;

    @BeforeEach
    void setUp() {
        parser = new TextToolCallParser(new ToolRegistry(), new ObjectMapper());
    }

    @Test
    void parsesMalformedGeminiFunctionMarkup() {
        String content = """
            <function(update_application_status)},{"applicationId":"607a8404-2397-4a7e-a536-2dba505f4fc5","status":"INTERVIEW"}"></function>
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertEquals(1, result.toolCalls().size());
        assertEquals("update_application_status", result.toolCalls().getFirst().name());
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("INTERVIEW"));
        assertTrue(result.sanitizedContent().isBlank());
    }

    @Test
    void parsesGroqEqualsJsonFunctionMarkup() {
        String content = """
            <function=search_applications={"company": "snapmint"}</function>
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertEquals(1, result.toolCalls().size());
        assertEquals("search_applications", result.toolCalls().getFirst().name());
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("snapmint"));
        assertTrue(result.sanitizedContent().isBlank());
    }

    @Test
    void parsesGroqSpaceSeparatedFunctionMarkup() {
        String content = """
            <function=search_applications {"company": "snapmint", "status": "APPLIED"}</function>
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertEquals(1, result.toolCalls().size());
        assertEquals("search_applications", result.toolCalls().getFirst().name());
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("snapmint"));
        assertTrue(result.sanitizedContent().isBlank());
    }

    @Test
    void parsesStandardFunctionMarkup() {
        String content = """
            Sure.<function=search_applications>{"company":"Snapmint"}</function>
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertEquals(1, result.toolCalls().size());
        assertEquals("search_applications", result.toolCalls().getFirst().name());
        assertEquals("Sure.", result.sanitizedContent());
    }

    @Test
    void parsesBareJsonWithIdField() {
        String content = """
            I will now update the status of this application. {"id":"607a8404-2397-4a7e-a536-2dba505f4fc5","status":"INTERVIEW"}
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertEquals(1, result.toolCalls().size());
        assertEquals("update_application_status", result.toolCalls().getFirst().name());
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("\"applicationId\":\"607a8404-2397-4a7e-a536-2dba505f4fc5\""));
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("INTERVIEW"));
        assertEquals("I will now update the status of this application.", result.sanitizedContent());
    }

    @Test
    void parsesBareJsonWithApplicationIdField() {
        String content = """
            Done. {"applicationId":"607a8404-2397-4a7e-a536-2dba505f4fc5","status":"INTERVIEW"}
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertEquals(1, result.toolCalls().size());
        assertEquals("update_application_status", result.toolCalls().getFirst().name());
        assertEquals("Done.", result.sanitizedContent());
    }

    @Test
    void ignoresBareJsonWithoutStatusOrUuid() {
        String content = """
            Here is metadata {"name":"Snapmint","role":"Software Engineer 1"}
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertTrue(result.toolCalls().isEmpty());
        assertEquals(content.trim(), result.sanitizedContent());
    }

    @Test
    void preservesWhitespaceWhenStrippingBareJson() {
        String content = """
            I've located your Snapmint application and I am going to change its status to INTERVIEW. {"id":"607a8404-2397-4a7e-a536-2dba505f4fc5","status":"INTERVIEW"}
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertEquals(1, result.toolCalls().size());
        assertEquals(
            "I've located your Snapmint application and I am going to change its status to INTERVIEW.",
            result.sanitizedContent()
        );
    }

    @Test
    void parsesJsonToolEnvelopeAndStripsNullOptionalFields() {
        String content = """
            {"name": "search_applications", "arguments": {"company": "Groww", "status": null, "page": 1, "size": 10}}
            """;

        TextToolCallParser.ParseResult result = parser.parse(content);

        assertEquals(1, result.toolCalls().size());
        assertEquals("search_applications", result.toolCalls().getFirst().name());
        assertTrue(result.toolCalls().getFirst().argumentsJson().contains("Groww"));
        assertFalse(result.toolCalls().getFirst().argumentsJson().contains("status"));
    }

    @Test
    void stripFunctionMarkupRemovesBlocks() {
        String stripped = parser.stripFunctionMarkup(
            "hello <function=update_application_status>{\"status\":\"APPLIED\"}</function> world"
        );

        assertEquals("hello  world", stripped);
        assertFalse(stripped.contains("function"));
    }
}
