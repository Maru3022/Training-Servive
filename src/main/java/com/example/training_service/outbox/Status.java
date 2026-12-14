package com.example.training_service.outbox;

public enum Status {
    PENDING,
    PROCESSING,
    RETRY_WAIT,
    SENT,
    DEAD
}
