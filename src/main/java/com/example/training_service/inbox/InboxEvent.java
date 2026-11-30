package com.example.training_service.inbox;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "inbox")
@Getter
@Setter
public class InboxEvent {

    @Id
    @Column(name = "event_id", length = 128)
    private String eventId;

    @Column(name = "topic")
    private String topic;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    @PrePersist
    public void prePersist() {
        if (processedAt == null) {
            processedAt = LocalDateTime.now();
        }
    }
}