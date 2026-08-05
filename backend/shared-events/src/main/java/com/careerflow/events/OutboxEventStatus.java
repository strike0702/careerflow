package com.careerflow.events;

public enum OutboxEventStatus {
    PENDING,
    PUBLISHED,
    FAILED
}
