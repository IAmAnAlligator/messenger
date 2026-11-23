package com.jeannimi.messenger.application.outbox.service;

import static org.mockito.Mockito.*;

import com.jeannimi.messenger.application.outbox.OutboxBatchRequest;
import com.jeannimi.messenger.application.outbox.OutboxEventData;
import com.jeannimi.messenger.application.outbox.OutboxStatus;
import com.jeannimi.messenger.application.port.out.messaging.MessageBrokerPort;
import com.jeannimi.messenger.application.port.out.repository.OutboxRepositoryPort;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import com.jeannimi.messenger.domain.outbox.OutboxEventId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxPublishServiceTest {

  @Mock private OutboxRepositoryPort outboxRepository;

  @Mock private OutboxStatusService outboxStatusService;

  @Mock private MessageBrokerPort messageBroker;

  @InjectMocks private OutboxPublishService outboxPublishService;

  private static final OutboxEventData EVENT_1 = createEvent(1, 11, 21, 0);

  private static final OutboxEventData EVENT_2 = createEvent(2, 12, 22, 1);

  private static final OutboxEventData EVENT_3 = createEvent(3, 13, 23, 2);

  private static OutboxEventData createEvent(
      long id, long eventId, long aggregateId, int attemptCount) {

    return new OutboxEventData(
        new OutboxEventId(uuid(id)),
        new EventId(uuid(eventId)),
        "chat.messages",
        "MessageSent",
        new AggregateId(uuid(aggregateId)),
        "{\"message\":\"test\"}",
        attemptCount,
        Instant.parse("2026-11-23T12:00:00Z"));
  }

  private static UUID uuid(long value) {
    return new UUID(0, value);
  }

  @Test
  void publishBatch_shouldDoNothing_whenNoEventsFound() {

    // Arrange
    when(outboxRepository.findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100)))
        .thenReturn(List.of());

    // Act
    outboxPublishService.publishBatch();

    // Assert
    verify(outboxRepository).findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100));

    verifyNoInteractions(messageBroker, outboxStatusService);
  }

  @Test
  void publishBatch_shouldPublishEvent_whenEventIsFound() {

    // Arrange
    when(outboxRepository.findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100)))
        .thenReturn(List.of(EVENT_1));

    // Act
    outboxPublishService.publishBatch();

    // Assert
    verify(messageBroker)
        .publish(
            EVENT_1.topic(),
            EVENT_1.eventId(),
            EVENT_1.aggregateId(),
            EVENT_1.eventType(),
            EVENT_1.payload());

    verify(outboxStatusService).markSent(EVENT_1.id());

    verifyNoMoreInteractions(messageBroker, outboxStatusService);
  }

  @Test
  void publishBatch_shouldPublishAllEvents_whenMultipleEventsFound() {

    // Arrange
    when(outboxRepository.findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100)))
        .thenReturn(List.of(EVENT_1, EVENT_2, EVENT_3));

    // Act
    outboxPublishService.publishBatch();

    // Assert
    verify(messageBroker)
        .publish(
            EVENT_1.topic(),
            EVENT_1.eventId(),
            EVENT_1.aggregateId(),
            EVENT_1.eventType(),
            EVENT_1.payload());

    verify(messageBroker)
        .publish(
            EVENT_2.topic(),
            EVENT_2.eventId(),
            EVENT_2.aggregateId(),
            EVENT_2.eventType(),
            EVENT_2.payload());

    verify(messageBroker)
        .publish(
            EVENT_3.topic(),
            EVENT_3.eventId(),
            EVENT_3.aggregateId(),
            EVENT_3.eventType(),
            EVENT_3.payload());

    verify(outboxStatusService).markSent(EVENT_1.id());
    verify(outboxStatusService).markSent(EVENT_2.id());
    verify(outboxStatusService).markSent(EVENT_3.id());

    verifyNoMoreInteractions(messageBroker, outboxStatusService);
  }

  @Test
  void publishBatch_shouldRequestBatchOf100Events() {

    // Arrange
    when(outboxRepository.findBatch(any(OutboxBatchRequest.class))).thenReturn(List.of());

    // Act
    outboxPublishService.publishBatch();

    // Assert
    verify(outboxRepository).findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100));
  }

  @Test
  void publishBatch_shouldHandleFailure_whenPublishingFails() {

    // Arrange
    when(outboxRepository.findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100)))
        .thenReturn(List.of(EVENT_1));

    doThrow(new RuntimeException("Broker unavailable"))
        .when(messageBroker)
        .publish(
            EVENT_1.topic(),
            EVENT_1.eventId(),
            EVENT_1.aggregateId(),
            EVENT_1.eventType(),
            EVENT_1.payload());

    // Act
    outboxPublishService.publishBatch();

    // Assert
    verify(messageBroker)
        .publish(
            EVENT_1.topic(),
            EVENT_1.eventId(),
            EVENT_1.aggregateId(),
            EVENT_1.eventType(),
            EVENT_1.payload());

    verify(outboxStatusService).handleFailure(EVENT_1.id(), EVENT_1.attemptCount());

    verify(outboxStatusService, never()).markSent(any());
  }

  @Test
  void publishBatch_shouldContinueProcessing_whenOneEventFails() {

    // Arrange
    when(outboxRepository.findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100)))
        .thenReturn(List.of(EVENT_1, EVENT_2));

    doThrow(new RuntimeException("Broker unavailable"))
        .when(messageBroker)
        .publish(
            EVENT_1.topic(),
            EVENT_1.eventId(),
            EVENT_1.aggregateId(),
            EVENT_1.eventType(),
            EVENT_1.payload());

    // Act
    outboxPublishService.publishBatch();

    // Assert
    verify(outboxStatusService).handleFailure(EVENT_1.id(), EVENT_1.attemptCount());

    verify(messageBroker)
        .publish(
            EVENT_2.topic(),
            EVENT_2.eventId(),
            EVENT_2.aggregateId(),
            EVENT_2.eventType(),
            EVENT_2.payload());

    verify(outboxStatusService).markSent(EVENT_2.id());
  }

  @Test
  void publishBatch_shouldPassCurrentAttemptCount_whenPublishingFails() {

    // Arrange
    when(outboxRepository.findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100)))
        .thenReturn(List.of(EVENT_3));

    doThrow(new RuntimeException("Broker unavailable"))
        .when(messageBroker)
        .publish(
            EVENT_3.topic(),
            EVENT_3.eventId(),
            EVENT_3.aggregateId(),
            EVENT_3.eventType(),
            EVENT_3.payload());

    // Act
    outboxPublishService.publishBatch();

    // Assert
    verify(outboxStatusService).handleFailure(EVENT_3.id(), 2);
  }

  @Test
  void publishBatch_shouldHandleFailure_whenMarkSentFails() {

    // Arrange
    when(outboxRepository.findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 100)))
        .thenReturn(List.of(EVENT_1));

    doThrow(new RuntimeException("Database unavailable"))
        .when(outboxStatusService)
        .markSent(EVENT_1.id());

    // Act
    outboxPublishService.publishBatch();

    // Assert
    verify(messageBroker)
        .publish(
            EVENT_1.topic(),
            EVENT_1.eventId(),
            EVENT_1.aggregateId(),
            EVENT_1.eventType(),
            EVENT_1.payload());

    verify(outboxStatusService).markSent(EVENT_1.id());

    verify(outboxStatusService).handleFailure(EVENT_1.id(), EVENT_1.attemptCount());
  }
}
