package com.example.training_service.outbox;

public enum Status {
    PENDING, SENT, FAILED, DEAD_LETTER
}
