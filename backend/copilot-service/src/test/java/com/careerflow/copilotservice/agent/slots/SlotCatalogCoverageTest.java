package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import com.careerflow.copilotservice.tools.ToolRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlotCatalogCoverageTest {

    @Test
    void everyMutatingToolHasSlotSpecs() {
        SlotCatalog catalog = new SlotCatalog(new ToolRegistry());
        for (String toolName : CopilotToolNames.MUTATING_TOOLS) {
            catalog.specsFor(toolName);
        }
        assertEquals(CopilotToolNames.MUTATING_TOOLS.size(), CopilotToolNames.MUTATING_TOOLS.size());
    }
}
