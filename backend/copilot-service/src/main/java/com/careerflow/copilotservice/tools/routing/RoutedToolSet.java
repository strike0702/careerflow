package com.careerflow.copilotservice.tools.routing;

import java.util.List;

public record RoutedToolSet(
    List<String> toolNames,
    boolean fallbackUsed,
    boolean fullCatalog
) {
    public RoutedToolSet {
        toolNames = List.copyOf(toolNames);
    }
}
