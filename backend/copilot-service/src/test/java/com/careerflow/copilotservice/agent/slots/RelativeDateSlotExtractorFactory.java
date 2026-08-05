package com.careerflow.copilotservice.agent.slots;

import java.time.Clock;

public final class RelativeDateSlotExtractorFactory {

    private RelativeDateSlotExtractorFactory() {
    }

    public static RelativeDateSlotExtractor create(SlotCatalog slotCatalog, Clock clock) {
        return new RelativeDateSlotExtractor(slotCatalog, clock);
    }
}
