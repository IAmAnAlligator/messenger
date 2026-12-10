package com.jeannimi.messenger.integration.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.out.persistence.entity.OutboxEventJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.repository.OutboxJpaRepository;
import com.jeannimi.messenger.domain.outbox.OutboxStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@DataJpaTest(
    properties = {
      "spring.jpa.show-sql=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class OutboxEventJpaRepositoryIT extends AbstractPostgresIntegrationTest {

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_outbox_it");
  }

  @Autowired private OutboxJpaRepository repository;

  // ---------------------------------------------------------
  // save
  // ---------------------------------------------------------

  @Test
  void shouldSaveNewOutboxEvent() {

    UUID id = UUID.randomUUID();
    UUID eventId = UUID.randomUUID();
    UUID aggregateId = UUID.randomUUID();

    Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    Instant nextAttemptAt = createdAt.plusSeconds(60);

    OutboxEventJpaEntity event =
        new OutboxEventJpaEntity(
            id,
            eventId,
            "chat.events",
            "CHAT_CREATED",
            aggregateId,
            OutboxStatus.NEW,
            "{\"chatId\":\"test\"}",
            createdAt,
            0,
            nextAttemptAt);

    OutboxEventJpaEntity saved = repository.saveAndFlush(event);

    assertThat(saved.getId()).isEqualTo(id);

    assertThat(repository.findById(id))
        .isPresent()
        .get()
        .satisfies(
            result -> {
              assertThat(result.getEventId()).isEqualTo(eventId);
              assertThat(result.getTopic()).isEqualTo("chat.events");
              assertThat(result.getEventType()).isEqualTo("CHAT_CREATED");
              assertThat(result.getAggregateId()).isEqualTo(aggregateId);
              assertThat(result.getStatus()).isEqualTo(OutboxStatus.NEW);
              assertThat(result.getPayload()).isEqualTo("{\"chatId\":\"test\"}");
              assertThat(result.getAttemptCount()).isZero();
              assertThat(result.getCreatedAt()).isEqualTo(createdAt);
              assertThat(result.getNextAttemptAt()).isEqualTo(nextAttemptAt);
            });
  }

  // ---------------------------------------------------------
  // findBatch
  // ---------------------------------------------------------

  @Test
  void shouldReturnNewEvents() {

    UUID firstId = insertEvent(OutboxStatus.NEW);
    UUID secondId = insertEvent(OutboxStatus.NEW);

    List<OutboxEventJpaEntity> result =
        repository.findBatch(OutboxStatus.NEW, PageRequest.of(0, 10));

    assertThat(result).extracting(OutboxEventJpaEntity::getId).contains(firstId, secondId);
  }

  @Test
  void shouldNotReturnEventsWithDifferentStatus() {

    UUID sentId = insertEvent(OutboxStatus.SENT);
    UUID failedId = insertEvent(OutboxStatus.FAILED);

    List<OutboxEventJpaEntity> result =
        repository.findBatch(OutboxStatus.NEW, PageRequest.of(0, 10));

    assertThat(result).extracting(OutboxEventJpaEntity::getId).doesNotContain(sentId, failedId);
  }

  @Test
  void shouldNotReturnEventsWhenNextAttemptIsInFuture() {

    UUID id = insertEvent(OutboxStatus.NEW, Instant.now().plusSeconds(3600));

    List<OutboxEventJpaEntity> result =
        repository.findBatch(OutboxStatus.NEW, PageRequest.of(0, 10));

    assertThat(result).extracting(OutboxEventJpaEntity::getId).doesNotContain(id);
  }

  @Test
  void shouldReturnEventsOrderedById() {

    UUID thirdId = UUID.fromString("00000000-0000-0000-0000-000000000003");

    UUID firstId = UUID.fromString("00000000-0000-0000-0000-000000000001");

    UUID secondId = UUID.fromString("00000000-0000-0000-0000-000000000002");

    insertEvent(firstId, OutboxStatus.NEW);
    insertEvent(thirdId, OutboxStatus.NEW);
    insertEvent(secondId, OutboxStatus.NEW);

    List<OutboxEventJpaEntity> result =
        repository.findBatch(OutboxStatus.NEW, PageRequest.of(0, 10));

    assertThat(result)
        .extracting(OutboxEventJpaEntity::getId)
        .containsExactly(firstId, secondId, thirdId);
  }

  @Test
  void shouldRespectBatchSize() {

    insertEvent(OutboxStatus.NEW);
    insertEvent(OutboxStatus.NEW);
    insertEvent(OutboxStatus.NEW);

    List<OutboxEventJpaEntity> result =
        repository.findBatch(OutboxStatus.NEW, PageRequest.of(0, 2));

    assertThat(result).hasSize(2);
  }

  @Test
  void shouldReturnEmptyListWhenNoEventsMatchStatus() {

    insertEvent(OutboxStatus.SENT);
    insertEvent(OutboxStatus.FAILED);

    List<OutboxEventJpaEntity> result =
        repository.findBatch(OutboxStatus.NEW, PageRequest.of(0, 10));

    assertThat(result).isEmpty();
  }

  // ---------------------------------------------------------
  // markSent
  // ---------------------------------------------------------

  @Test
  void shouldMarkEventAsSent() {

    UUID id = insertEvent(OutboxStatus.NEW);

    int updated = repository.markSent(id);

    assertThat(updated).isEqualTo(1);
    assertStatus(id, OutboxStatus.SENT);
  }

  @Test
  void shouldNotMarkEventAsSentWhenNotNew() {

    UUID id = insertEvent(OutboxStatus.FAILED);

    int updated = repository.markSent(id);

    assertThat(updated).isZero();
    assertStatus(id, OutboxStatus.FAILED);
  }

  @Test
  void shouldReturnZeroWhenMarkingNonExistingEventAsSent() {

    int updated = repository.markSent(UUID.randomUUID());

    assertThat(updated).isZero();
  }

  // ---------------------------------------------------------
  // registerFinalFailure
  // ---------------------------------------------------------

  @Test
  void shouldRegisterFinalFailure() {

    UUID id = insertEvent(OutboxStatus.NEW);

    int updated = repository.registerFinalFailure(id);

    assertThat(updated).isEqualTo(1);

    assertStatus(id, OutboxStatus.FAILED);
    assertAttemptCount(id, 1);
  }

  @Test
  void shouldNotRegisterFinalFailureWhenNotNew() {

    UUID id = insertEvent(OutboxStatus.SENT);

    int updated = repository.registerFinalFailure(id);

    assertThat(updated).isZero();

    assertStatus(id, OutboxStatus.SENT);
    assertAttemptCount(id, 0);
  }

  // ---------------------------------------------------------
  // scheduleRetry
  // ---------------------------------------------------------

  @Test
  void shouldScheduleRetryAndIncrementAttemptCount() {

    UUID id = insertEvent(OutboxStatus.NEW);

    Instant nextAttemptAt = Instant.now().plusSeconds(300).truncatedTo(ChronoUnit.MICROS);

    int updated = repository.scheduleRetry(id, nextAttemptAt);

    assertThat(updated).isEqualTo(1);

    assertStatus(id, OutboxStatus.NEW);
    assertAttemptCount(id, 1);
    assertNextAttemptAt(id, nextAttemptAt);
  }

  @Test
  void shouldIncrementAttemptCountOnEveryRetry() {

    UUID id = insertEvent(OutboxStatus.NEW);

    Instant firstRetry = Instant.now().plusSeconds(60).truncatedTo(ChronoUnit.MICROS);

    Instant secondRetry = Instant.now().plusSeconds(120).truncatedTo(ChronoUnit.MICROS);

    repository.scheduleRetry(id, firstRetry);

    assertAttemptCount(id, 1);

    repository.scheduleRetry(id, secondRetry);

    assertAttemptCount(id, 2);
    assertNextAttemptAt(id, secondRetry);
  }

  @Test
  void shouldNotScheduleRetryWhenNotNew() {

    UUID id = insertEvent(OutboxStatus.SENT);

    Instant nextAttemptAt = Instant.now().plusSeconds(300).truncatedTo(ChronoUnit.MICROS);

    int updated = repository.scheduleRetry(id, nextAttemptAt);

    assertThat(updated).isZero();

    assertStatus(id, OutboxStatus.SENT);
    assertAttemptCount(id, 0);
  }

  @Test
  void shouldReturnZeroWhenSchedulingRetryForNonExistingEvent() {

    int updated = repository.scheduleRetry(UUID.randomUUID(), Instant.now().plusSeconds(300));

    assertThat(updated).isZero();
  }

  // ---------------------------------------------------------
  // Test helpers
  // ---------------------------------------------------------

  private UUID insertEvent(OutboxStatus status) {

    return insertEvent(UUID.randomUUID(), status);
  }

  private UUID insertEvent(OutboxStatus status, Instant nextAttemptAt) {

    UUID id = UUID.randomUUID();

    insertEvent(id, UUID.randomUUID(), status, nextAttemptAt);

    return id;
  }

  private UUID insertEvent(UUID id, OutboxStatus status) {

    return insertEvent(id, UUID.randomUUID(), status, Instant.now().minusSeconds(60));
  }

  private UUID insertEvent(UUID id, UUID eventId, OutboxStatus status, Instant nextAttemptAt) {

    Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    jdbcTemplate.update(
        """
        INSERT INTO outbox_events (
            id,
            event_id,
            topic,
            event_type,
            aggregate_id,
            status,
            payload,
            created_at,
            attempt_count,
            next_attempt_at
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        id,
        eventId,
        "chat.events",
        "CHAT_CREATED",
        UUID.randomUUID(),
        status.name(),
        "{\"test\":true}",
        Timestamp.from(createdAt),
        0,
        Timestamp.from(nextAttemptAt));

    return id;
  }

  private void assertStatus(UUID id, OutboxStatus expectedStatus) {

    String status =
        jdbcTemplate.queryForObject(
            "SELECT status FROM outbox_events WHERE id = ?", String.class, id);

    assertThat(status).isEqualTo(expectedStatus.name());
  }

  private void assertAttemptCount(UUID id, int expectedCount) {

    Integer attemptCount =
        jdbcTemplate.queryForObject(
            "SELECT attempt_count FROM outbox_events WHERE id = ?", Integer.class, id);

    assertThat(attemptCount).isEqualTo(expectedCount);
  }

  private void assertNextAttemptAt(UUID id, Instant expected) {

    Timestamp timestamp =
        jdbcTemplate.queryForObject(
            "SELECT next_attempt_at FROM outbox_events WHERE id = ?", Timestamp.class, id);

    assertThat(timestamp).isNotNull();
    assertThat(timestamp.toInstant()).isEqualTo(expected);
  }
}
