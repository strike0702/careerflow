package com.careerflow.copilotservice.agent;

import java.util.ArrayList;
import java.util.List;

final class SynthesisChunker {

    private static final int TARGET_CHUNK_SIZE = 48;

    private SynthesisChunker() {
    }

    static List<String> chunk(String content) {
        if (content == null || content.isEmpty()) {
            return List.of();
        }
        if (content.length() <= TARGET_CHUNK_SIZE) {
            return List.of(content);
        }

        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < content.length()) {
            int end = Math.min(start + TARGET_CHUNK_SIZE, content.length());
            if (end < content.length()) {
                int splitAt = end;
                while (splitAt > start && !Character.isWhitespace(content.charAt(splitAt - 1))) {
                    splitAt--;
                }
                if (splitAt == start) {
                    splitAt = end;
                }
                end = splitAt;
            }
            chunks.add(content.substring(start, end));
            start = end;
        }
        return chunks;
    }
}
