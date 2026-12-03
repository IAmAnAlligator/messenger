package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.OutboxEventJpaEntity;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import com.jeannimi.messenger.domain.outbox.OutboxEvent;
import com.jeannimi.messenger.domain.outbox.OutboxEventId;
import com.jeannimi.messenger.domain.outbox.OutboxStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxEventPersistenceMapperTest {

  private static final UUID OUTBOX_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID EVENT_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final UUID AGGREGATE_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");

  private static final String TOPIC = "chat.messages";
  private static final String EVENT_TYPE = "MESSAGE_CREATED";
  private static final String PAYLOAD = "{\"messageId\":\"123\"}";

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final Instant NEXT_ATTEMPT_AT = Instant.parse("2026-01-01T10:01:00Z");

  private static final int ATTEMPT_COUNT = 3;

  private final OutboxEventPersistenceMapper mapper = new OutboxEventPersistenceMapper();

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapAllFields() {
    OutboxEventJpaEntity entity = createEntity();

    OutboxEvent result = mapper.toDomain(entity);

    assertEquals(new OutboxEventId(OUTBOX_ID), result.getId());
    assertEquals(new EventId(EVENT_ID), result.getEventId());
    assertEquals(TOPIC, result.getTopic());
    assertEquals(EVENT_TYPE, result.getEventType());
    assertEquals(new AggregateId(AGGREGATE_ID), result.getAggregateId());
    assertEquals(OutboxStatus.NEW, result.getStatus());
    assertEquals(PAYLOAD, result.getPayload());
    assertEquals(CREATED_AT, result.getCreatedAt());
    assertEquals(ATTEMPT_COUNT, result.getAttemptCount());
    assertEquals(NEXT_ATTEMPT_AT, result.getNextAttemptAt());
  }

  @Test
  void toEntityShouldReturnNullWhenEventIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapAllFields() {
    OutboxEvent event =
        OutboxEvent.reconstitute(
            new OutboxEventId(OUTBOX_ID),
            new EventId(EVENT_ID),
            TOPIC,
            EVENT_TYPE,
            new AggregateId(AGGREGATE_ID),
            OutboxStatus.NEW,
            PAYLOAD,
            CREATED_AT,
            ATTEMPT_COUNT,
            NEXT_ATTEMPT_AT);

    OutboxEventJpaEntity result = mapper.toEntity(event);

    assertEquals(OUTBOX_ID, result.getId());
    assertEquals(EVENT_ID, result.getEventId());
    assertEquals(TOPIC, result.getTopic());
    assertEquals(EVENT_TYPE, result.getEventType());
    assertEquals(AGGREGATE_ID, result.getAggregateId());
    assertEquals(OutboxStatus.NEW, result.getStatus());
    assertEquals(PAYLOAD, result.getPayload());
    assertEquals(CREATED_AT, result.getCreatedAt());
    assertEquals(ATTEMPT_COUNT, result.getAttemptCount());
    assertEquals(NEXT_ATTEMPT_AT, result.getNextAttemptAt());
  }

  private OutboxEventJpaEntity createEntity() {
    return new OutboxEventJpaEntity(
        OUTBOX_ID,
        EVENT_ID,
        TOPIC,
        EVENT_TYPE,
        AGGREGATE_ID,
        OutboxStatus.NEW,
        PAYLOAD,
        CREATED_AT,
        ATTEMPT_COUNT,
        NEXT_ATTEMPT_AT);
  }
}
