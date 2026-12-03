package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.ProcessedEventJpaEntity;
import com.jeannimi.messenger.application.outbox.OutboxCreateData;
import com.jeannimi.messenger.application.outbox.OutboxEventData;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.event.ProcessedEvent;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import com.jeannimi.messenger.domain.outbox.OutboxEvent;
import com.jeannimi.messenger.domain.outbox.OutboxEventId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProcessedEventPersistenceMapperTest {

  private static final UUID EVENT_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID OUTBOX_UUID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final UUID AGGREGATE_UUID =
      UUID.fromString("30000000-0000-0000-0000-000000000001");

  private static final Instant PROCESSED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final Instant NEXT_ATTEMPT_AT = Instant.parse("2026-12-03T12:05:00Z");

  private static final String TOPIC = "chat.messages";
  private static final String EVENT_TYPE = "MESSAGE_CREATED";
  private static final String PAYLOAD = "{\"messageId\":\"123\"}";

  private final ProcessedEventPersistenceMapper mapper = new ProcessedEventPersistenceMapper();

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapAllFields() {
    ProcessedEventJpaEntity entity = new ProcessedEventJpaEntity(EVENT_UUID, PROCESSED_AT);

    ProcessedEvent result = mapper.toDomain(entity);

    assertEquals(new EventId(EVENT_UUID), result.getId());
    assertEquals(PROCESSED_AT, result.getProcessedAt());
  }

  @Test
  void toEntityShouldReturnNullWhenProcessedEventIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapAllFields() {
    ProcessedEvent processedEvent =
        ProcessedEvent.reconstitute(new EventId(EVENT_UUID), PROCESSED_AT);

    ProcessedEventJpaEntity result = mapper.toEntity(processedEvent);

    assertEquals(EVENT_UUID, result.getEventId());
    assertEquals(PROCESSED_AT, result.getProcessedAt());
  }

  @Test
  void outboxEventToDomainShouldMapAllFields() {
    OutboxCreateData data =
        new OutboxCreateData(
            new OutboxEventId(OUTBOX_UUID),
            new EventId(EVENT_UUID),
            TOPIC,
            EVENT_TYPE,
            new AggregateId(AGGREGATE_UUID),
            PAYLOAD);

    OutboxEvent result =
        ProcessedEventPersistenceMapper.OutboxEventPersistenceMapper.toDomain(data);

    assertEquals(new OutboxEventId(OUTBOX_UUID), result.getId());
    assertEquals(new EventId(EVENT_UUID), result.getEventId());
    assertEquals(TOPIC, result.getTopic());
    assertEquals(EVENT_TYPE, result.getEventType());
    assertEquals(new AggregateId(AGGREGATE_UUID), result.getAggregateId());
    assertEquals(PAYLOAD, result.getPayload());
  }

  @Test
  void outboxEventToDataShouldMapAllFields() {
    OutboxEvent event =
        OutboxEvent.reconstitute(
            new OutboxEventId(OUTBOX_UUID),
            new EventId(EVENT_UUID),
            TOPIC,
            EVENT_TYPE,
            new AggregateId(AGGREGATE_UUID),
            com.jeannimi.messenger.domain.outbox.OutboxStatus.NEW,
            PAYLOAD,
            PROCESSED_AT,
            2,
            NEXT_ATTEMPT_AT);

    OutboxEventData result =
        ProcessedEventPersistenceMapper.OutboxEventPersistenceMapper.toData(event);

    assertEquals(new OutboxEventId(OUTBOX_UUID), result.id());
    assertEquals(new EventId(EVENT_UUID), result.eventId());
    assertEquals(TOPIC, result.topic());
    assertEquals(EVENT_TYPE, result.eventType());
    assertEquals(new AggregateId(AGGREGATE_UUID), result.aggregateId());
    assertEquals(PAYLOAD, result.payload());
    assertEquals(2, result.attemptCount());
    assertEquals(NEXT_ATTEMPT_AT, result.nextAttemptAt());
  }
}
