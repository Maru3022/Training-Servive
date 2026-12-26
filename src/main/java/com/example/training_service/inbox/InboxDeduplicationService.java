package com.example.training_service.inbox;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class InboxDeduplicationService {

    private final InboxEventRepository inboxEventRepository;

    @Transactional
    public boolean markIfFirst(String topic, String eventIdentity) {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("topic is required for Inbox deduplication");
        }
        if (eventIdentity == null || eventIdentity.isBlank()) {
            throw new IllegalArgumentException("event identity is required for Inbox deduplication");
        }

        return inboxEventRepository.insertIfAbsent(hash(topic + "\n" + eventIdentity), topic) == 1;
    }

    private String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available", impossible);
        }
    }
}
