package com.careerflow.copilotservice.agent;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SynthesisChunkerTest {

    @Test
    void blankInputReturnsEmptyList() {
        assertEquals(List.of(), SynthesisChunker.chunk(null));
        assertEquals(List.of(), SynthesisChunker.chunk(""));
    }

    @Test
    void shortContentStaysSingleChunk() {
        assertEquals(List.of("hello"), SynthesisChunker.chunk("hello"));
    }

    @Test
    void concatenationRoundTrip() {
        String content = """
            ### Applications that may need a follow-up this week

            | Company | Job Title | Applied Date |
            | Snapmint | Software Engineer 1 | 2026-07-16 |
            """;
        List<String> chunks = SynthesisChunker.chunk(content);
        assertTrue(chunks.size() > 1);
        assertEquals(content, String.join("", chunks));
    }

    @Test
    void preservesMarkdownAndNewlines() {
        String content = "Line one\nLine two\n\n| A | B |";
        assertEquals(content, String.join("", SynthesisChunker.chunk(content)));
    }
}
