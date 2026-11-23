package com.jeannimi.messenger.application.outbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.application.outbox.OutboxCreateData;
import com.jeannimi.messenger.application.port.out.common.IdGenerator;
import com.jeannimi.messenger.application.port.out.repository.OutboxRepositoryPort;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import com.jeannimi.messenger.domain.outbox.OutboxEventId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxServiceTest {

  @Mock private OutboxRepositoryPort outboxRepository;

  @Mock private IdGenerator idGenerator;

  @InjectMocks private OutboxService outboxService;

  private static final String TOPIC = "chat.messages";
  private static final String EVENT_TYPE = "MessageSent";
  private static final String PAYLOAD = "{\"messageId\":\"123\"}";

  private static final UUID OUTBOX_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final UUID EVENT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000002");

  private static final AggregateId AGGREGATE_ID =
      new AggregateId(UUID.fromString("00000000-0000-0000-0000-000000000003"));

  @Test
  void saveEvent_shouldSaveOutboxEvent_whenDataIsValid() {

    // Arrange
    when(idGenerator.generate()).thenReturn(OUTBOX_UUID, EVENT_UUID);

    // Act
    outboxService.saveEvent(TOPIC, EVENT_TYPE, AGGREGATE_ID, PAYLOAD);

    // Assert
    ArgumentCaptor<OutboxCreateData> captor = ArgumentCaptor.forClass(OutboxCreateData.class);

    verify(outboxRepository).save(captor.capture());

    OutboxCreateData actual = captor.getValue();

    assertThat(actual.id()).isEqualTo(new OutboxEventId(OUTBOX_UUID));

    assertThat(actual.eventId()).isEqualTo(new EventId(EVENT_UUID));

    assertThat(actual.topic()).isEqualTo(TOPIC);
    assertThat(actual.eventType()).isEqualTo(EVENT_TYPE);
    assertThat(actual.aggregateId()).isEqualTo(AGGREGATE_ID);
    assertThat(actual.payload()).isEqualTo(PAYLOAD);

    verify(idGenerator, times(2)).generate();
  }

  @Test
  void saveEvent_shouldGenerateDifferentIds() {

    // Arrange
    when(idGenerator.generate()).thenReturn(OUTBOX_UUID, EVENT_UUID);

    // Act
    outboxService.saveEvent(TOPIC, EVENT_TYPE, AGGREGATE_ID, PAYLOAD);

    // Assert
    ArgumentCaptor<OutboxCreateData> captor = ArgumentCaptor.forClass(OutboxCreateData.class);

    verify(outboxRepository).save(captor.capture());

    OutboxCreateData actual = captor.getValue();

    assertThat(actual.id().value()).isNotEqualTo(actual.eventId().value());
  }

  @Test
  void saveEvent_shouldThrowException_whenTopicIsNull() {

    assertInvalidArgument(null, EVENT_TYPE, AGGREGATE_ID, PAYLOAD, "Topic is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenTopicIsEmpty() {

    assertInvalidArgument("", EVENT_TYPE, AGGREGATE_ID, PAYLOAD, "Topic is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenTopicIsBlank() {

    assertInvalidArgument("   ", EVENT_TYPE, AGGREGATE_ID, PAYLOAD, "Topic is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenEventTypeIsNull() {

    assertInvalidArgument(TOPIC, null, AGGREGATE_ID, PAYLOAD, "Event type is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenEventTypeIsEmpty() {

    assertInvalidArgument(TOPIC, "", AGGREGATE_ID, PAYLOAD, "Event type is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenEventTypeIsBlank() {

    assertInvalidArgument(TOPIC, "   ", AGGREGATE_ID, PAYLOAD, "Event type is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenAggregateIdIsNull() {

    assertInvalidArgument(TOPIC, EVENT_TYPE, null, PAYLOAD, "Aggregate id is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenPayloadIsNull() {

    assertInvalidArgument(TOPIC, EVENT_TYPE, AGGREGATE_ID, null, "Payload is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenPayloadIsEmpty() {

    assertInvalidArgument(TOPIC, EVENT_TYPE, AGGREGATE_ID, "", "Payload is empty");
  }

  @Test
  void saveEvent_shouldThrowException_whenPayloadIsBlank() {

    assertInvalidArgument(TOPIC, EVENT_TYPE, AGGREGATE_ID, "   ", "Payload is empty");
  }

  private void assertInvalidArgument(
      String topic,
      String eventType,
      AggregateId aggregateId,
      String payload,
      String expectedMessage) {

    // Act & Assert
    assertThatThrownBy(() -> outboxService.saveEvent(topic, eventType, aggregateId, payload))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(expectedMessage);

    verifyNoInteractions(outboxRepository, idGenerator);
  }
}
