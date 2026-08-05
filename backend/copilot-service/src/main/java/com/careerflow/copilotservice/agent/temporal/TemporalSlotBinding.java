package com.careerflow.copilotservice.agent.temporal;

public record TemporalSlotBinding(
    String compositeArg,
    String dateSlot,
    String timeSlot,
    String dateCueSlot
) {
    public TemporalSlotBinding(String compositeArg, String dateSlot, String timeSlot) {
        this(compositeArg, dateSlot, timeSlot, dateCueKey(dateSlot));
    }

    public boolean hasTimeSlot() {
        return timeSlot != null && !timeSlot.isBlank();
    }

    public static String dateCueKey(String dateSlot) {
        return "_" + dateSlot + "Cue";
    }
}
