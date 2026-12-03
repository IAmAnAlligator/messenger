package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.adapter.out.persistence.entity.OutboxEventJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.OutboxEventPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.OutboxJpaRepository;
import com.jeannimi.messenger.application.outbox.OutboxBatchRequest;
import com.jeannimi.messenger.application.outbox.OutboxCreateData;
import com.jeannimi.messenger.application.outbox.OutboxEventData;
import com.jeannimi.messenger.application.outbox.OutboxStatus;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import com.jeannimi.messenger.domain.outbox.OutboxEventId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class OutboxPersistenceAdapterTest {

  private static final UUID OUTBOX_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID SECOND_OUTBOX_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000002");
  private static final UUID EVENT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000003");
  private static final UUID AGGREGATE_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000004");

  private static final String TOPIC = "chat.messages";
  private static final String EVENT_TYPE = "MESSAGE_CREATED";
  private static final String PAYLOAD = "{\"messageId\":\"123\"}";

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");
  private static final Instant NEXT_ATTEMPT_AT = Instant.parse("2026-01-01T10:01:00Z");

  @Mock private OutboxJpaRepository outboxJpaRepository;

  private OutboxEventPersistenceMapper mapper;
  private OutboxPersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    mapper = new OutboxEventPersistenceMapper();
    adapter = new OutboxPersistenceAdapter(outboxJpaRepository, mapper);
  }

  @Test
  void shouldFindBatch() {
    OutboxEventJpaEntity firstEntity = createEntity(OUTBOX_UUID);
    OutboxEventJpaEntity secondEntity = createEntity(SECOND_OUTBOX_UUID);

    when(outboxJpaRepository.findBatch(
            com.jeannimi.messenger.domain.outbox.OutboxStatus.NEW, PageRequest.of(0, 20)))
        .thenReturn(List.of(firstEntity, secondEntity));

    List<OutboxEventData> result = adapter.findBatch(new OutboxBatchRequest(OutboxStatus.NEW, 20));

    assertThat(result).hasSize(2);

    assertThat(result.get(0).id()).isEqualTo(new OutboxEventId(OUTBOX_UUID));
    assertThat(result.get(0).eventId()).isEqualTo(new EventId(EVENT_UUID));
    assertThat(result.get(0).topic()).isEqualTo(TOPIC);
    assertThat(result.get(0).eventType()).isEqualTo(EVENT_TYPE);
    assertThat(result.get(0).aggregateId()).isEqualTo(new AggregateId(AGGREGATE_UUID));
    assertThat(result.get(0).payload()).isEqualTo(PAYLOAD);
    assertThat(result.get(0).attemptCount()).isZero();
    assertThat(result.get(0).nextAttemptAt()).isEqualTo(NEXT_ATTEMPT_AT);

    assertThat(result.get(1).id()).isEqualTo(new OutboxEventId(SECOND_OUTBOX_UUID));

    verify(outboxJpaRepository)
        .findBatch(com.jeannimi.messenger.domain.outbox.OutboxStatus.NEW, PageRequest.of(0, 20));
    verifyNoMoreInteractions(outboxJpaRepository);
  }

  @Test
  void shouldReturnEmptyListWhenBatchIsEmpty() {
    when(outboxJpaRepository.findBatch(
            com.jeannimi.messenger.domain.outbox.OutboxStatus.FAILED, PageRequest.of(0, 10)))
        .thenReturn(List.of());

    List<OutboxEventData> result =
        adapter.findBatch(new OutboxBatchRequest(OutboxStatus.FAILED, 10));

    assertThat(result).isEmpty();

    verify(outboxJpaRepository)
        .findBatch(com.jeannimi.messenger.domain.outbox.OutboxStatus.FAILED, PageRequest.of(0, 10));
    verifyNoMoreInteractions(outboxJpaRepository);
  }

  @Test
  void shouldMapApplicationStatusToDomainStatus() {
    when(outboxJpaRepository.findBatch(
            com.jeannimi.messenger.domain.outbox.OutboxStatus.SENT, PageRequest.of(0, 5)))
        .thenReturn(List.of());

    adapter.findBatch(new OutboxBatchRequest(OutboxStatus.SENT, 5));

    verify(outboxJpaRepository)
        .findBatch(com.jeannimi.messenger.domain.outbox.OutboxStatus.SENT, PageRequest.of(0, 5));
  }

  @Test
  void shouldSaveEvent() {
    OutboxCreateData createData =
        new OutboxCreateData(
            new OutboxEventId(OUTBOX_UUID),
            new EventId(EVENT_UUID),
            TOPIC,
            EVENT_TYPE,
            new AggregateId(AGGREGATE_UUID),
            PAYLOAD);

    when(outboxJpaRepository.save(any(OutboxEventJpaEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    OutboxEventData result = adapter.save(createData);

    assertThat(result).isNotNull();
    assertThat(result.id()).isEqualTo(new OutboxEventId(OUTBOX_UUID));
    assertThat(result.eventId()).isEqualTo(new EventId(EVENT_UUID));
    assertThat(result.topic()).isEqualTo(TOPIC);
    assertThat(result.eventType()).isEqualTo(EVENT_TYPE);
    assertThat(result.aggregateId()).isEqualTo(new AggregateId(AGGREGATE_UUID));
    assertThat(result.payload()).isEqualTo(PAYLOAD);
    assertThat(result.attemptCount()).isZero();
    assertThat(result.nextAttemptAt()).isNotNull();

    ArgumentCaptor<OutboxEventJpaEntity> captor =
        ArgumentCaptor.forClass(OutboxEventJpaEntity.class);

    verify(outboxJpaRepository).save(captor.capture());

    OutboxEventJpaEntity savedEntity = captor.getValue();

    assertThat(savedEntity.getId()).isEqualTo(OUTBOX_UUID);
    assertThat(savedEntity.getEventId()).isEqualTo(EVENT_UUID);
    assertThat(savedEntity.getTopic()).isEqualTo(TOPIC);
    assertThat(savedEntity.getEventType()).isEqualTo(EVENT_TYPE);
    assertThat(savedEntity.getAggregateId()).isEqualTo(AGGREGATE_UUID);
    assertThat(savedEntity.getStatus())
        .isEqualTo(com.jeannimi.messenger.domain.outbox.OutboxStatus.NEW);
    assertThat(savedEntity.getPayload()).isEqualTo(PAYLOAD);
    assertThat(savedEntity.getAttemptCount()).isZero();
    assertThat(savedEntity.getCreatedAt()).isNotNull();
    assertThat(savedEntity.getNextAttemptAt()).isNotNull();

    assertThat(result.nextAttemptAt()).isEqualTo(savedEntity.getNextAttemptAt());

    verifyNoMoreInteractions(outboxJpaRepository);
  }

  @Test
  void shouldMarkEventAsSent() {
    OutboxEventId id = new OutboxEventId(OUTBOX_UUID);

    adapter.markSent(id);

    verify(outboxJpaRepository).markSent(OUTBOX_UUID);
    verifyNoMoreInteractions(outboxJpaRepository);
  }

  @Test
  void shouldScheduleRetry() {
    OutboxEventId id = new OutboxEventId(OUTBOX_UUID);

    adapter.scheduleRetry(id, NEXT_ATTEMPT_AT);

    verify(outboxJpaRepository).scheduleRetry(OUTBOX_UUID, NEXT_ATTEMPT_AT);
    verifyNoMoreInteractions(outboxJpaRepository);
  }

  @Test
  void shouldRegisterFinalFailure() {
    OutboxEventId id = new OutboxEventId(OUTBOX_UUID);

    adapter.registerFinalFailure(id);

    verify(outboxJpaRepository).registerFinalFailure(OUTBOX_UUID);
    verifyNoMoreInteractions(outboxJpaRepository);
  }

  private OutboxEventJpaEntity createEntity(UUID id) {
    return new OutboxEventJpaEntity(
        id,
        EVENT_UUID,
        TOPIC,
        EVENT_TYPE,
        AGGREGATE_UUID,
        com.jeannimi.messenger.domain.outbox.OutboxStatus.NEW,
        PAYLOAD,
        CREATED_AT,
        0,
        NEXT_ATTEMPT_AT);
  }
}
