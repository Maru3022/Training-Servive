package com.example.training_service.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxProcessorTest {

    @Mock
    private OutboxEventRepository repository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @InjectMocks
    private OutboxProcessor processor;

    @BeforeEach
    void configureProcessor() {
        ReflectionTestUtils.setField(processor, "deadLetterTopic", "training.outbox.DLT");
        ReflectionTestUtils.setField(processor, "sendTimeoutMs", 1000L);
        ReflectionTestUtils.setField(processor, "retryBaseDelaySeconds", 1L);
    }

    @Test
    void successfulPublishMarksEventSentAndClearsRetryMetadata() {
        OutboxEvent event = event();
        event.setRetryCount(2);
        event.setErrorMessage("previous temporary failure");
        when(repository.findDuePending(eq(Status.PENDING), any(), any())).thenReturn(List.of(event));
        when(kafkaTemplate.send("training.events", "user-1", "{\"id\":1}"))
                .thenReturn(success());

        processor.processOutbox();

        assertEquals(Status.SENT, event.getStatus());
        assertNull(event.getNextAttemptAt());
        assertNull(event.getErrorMessage());
        assertNotNull(event.getProcessedAt());
        verify(repository).save(event);
    }

    @Test
    void transientKafkaFailureSchedulesExponentialRetry() {
        OutboxEvent event = event();
        when(repository.findDuePending(eq(Status.PENDING), any(), any())).thenReturn(List.of(event));
        when(kafkaTemplate.send("training.events", "user-1", "{\"id\":1}"))
                .thenReturn(failure("broker unavailable"));

        processor.processOutbox();

        assertEquals(Status.PENDING, event.getStatus());
        assertEquals(1, event.getRetryCount());
        assertNotNull(event.getNextAttemptAt());
        assertTrue(event.getErrorMessage().contains("broker unavailable"));
        verify(repository).save(event);
        verify(kafkaTemplate, never()).send(any(ProducerRecord.class));
    }

    @Test
    void exhaustedRetriesPublishOriginalEventToDeadLetterTopic() {
        OutboxEvent event = event();
        event.setRetryCount(4);
        event.setMaxRetries(5);
        when(repository.findDuePending(eq(Status.PENDING), any(), any())).thenReturn(List.of(event));
        when(kafkaTemplate.send("training.events", "user-1", "{\"id\":1}"))
                .thenReturn(failure("broker unavailable"));
        doReturn(success()).when(kafkaTemplate).send(any(ProducerRecord.class));

        processor.processOutbox();

        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(captor.capture());
        ProducerRecord<String, String> deadLetter = captor.getValue();
        assertEquals("training.outbox.DLT", deadLetter.topic());
        assertEquals("user-1", deadLetter.key());
        assertEquals("{\"id\":1}", deadLetter.value());
        assertEquals("training.events", new String(
                deadLetter.headers().lastHeader("original-topic").value(), java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(Status.DEAD_LETTER, event.getStatus());
        assertEquals(5, event.getRetryCount());
        assertNotNull(event.getProcessedAt());
        verify(repository).save(event);
    }

    @Test
    void failedDeadLetterPublishIsRetriedWithoutResendingOriginalTopic() {
        OutboxEvent event = event();
        event.setRetryCount(5);
        event.setErrorMessage("original broker failure");
        when(repository.findDuePending(eq(Status.PENDING), any(), any())).thenReturn(List.of(event));
        doReturn(failure("dlt unavailable")).when(kafkaTemplate).send(any(ProducerRecord.class));

        processor.processOutbox();

        verify(kafkaTemplate, never()).send("training.events", "user-1", "{\"id\":1}");
        verify(kafkaTemplate).send(any(ProducerRecord.class));
        assertEquals(Status.PENDING, event.getStatus());
        assertEquals(5, event.getRetryCount());
        assertNotNull(event.getNextAttemptAt());
        assertTrue(event.getErrorMessage().contains("dlt unavailable"));
        verify(repository).save(event);
    }

    private OutboxEvent event() {
        OutboxEvent event = new OutboxEvent();
        event.setId(42L);
        event.setTopic("training.events");
        event.setKey("user-1");
        event.setPayload("{\"id\":1}");
        event.setStatus(Status.PENDING);
        event.setRetryCount(0);
        event.setMaxRetries(5);
        return event;
    }

    private CompletableFuture<SendResult<String, String>> success() {
        return CompletableFuture.completedFuture(null);
    }

    private CompletableFuture<SendResult<String, String>> failure(String message) {
        return CompletableFuture.failedFuture(new IllegalStateException(message));
    }
}
