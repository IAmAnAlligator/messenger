package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.adapter.out.persistence.entity.NotificationOutboxJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.repository.NotificationOutboxJpaRepository;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.notification.NotificationChannel;
import com.jeannimi.messenger.domain.notification.NotificationOutbox;
import com.jeannimi.messenger.domain.notification.NotificationOutboxId;
import com.jeannimi.messenger.domain.notification.NotificationOutboxStatus;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationOutboxPersistenceAdapterTest {

  private static final UUID OUTBOX_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID SECOND_OUTBOX_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000002");
  private static final UUID EVENT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000003");
  private static final UUID MESSAGE_UUID = UUID.fromString("00000000-0000-0000-0000-000000000004");
  private static final UUID CHAT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000005");
  private static final UUID RECIPIENT_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000006");
  private static final UUID SENDER_UUID = UUID.fromString("00000000-0000-0000-0000-000000000007");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");
  private static final Instant NEXT_ATTEMPT_AT = Instant.parse("2026-01-01T10:05:00Z");

  private static final String CHAT_NAME = "Test chat";
  private static final String SENDER_USERNAME = "Sender";
  private static final String ERROR = "Push service unavailable";

  @Mock private NotificationOutboxJpaRepository repository;

  private NotificationOutboxPersistenceAdapter adapter;

  private NotificationOutbox task;

  @BeforeEach
  void setUp() {
    adapter = new NotificationOutboxPersistenceAdapter(repository);
    task = createTask(OUTBOX_UUID);
  }

  @Test
  void shouldSaveAllTasks() {
    NotificationOutbox secondTask = createTask(SECOND_OUTBOX_UUID);

    adapter.saveAll(List.of(task, secondTask));

    ArgumentCaptor<List<NotificationOutboxJpaEntity>> captor = ArgumentCaptor.forClass(List.class);

    verify(repository).saveAll(captor.capture());

    List<NotificationOutboxJpaEntity> entities = captor.getValue();

    assertThat(entities).hasSize(2);

    assertThat(entities.get(0).getId()).isEqualTo(OUTBOX_UUID);
    assertThat(entities.get(0).getEventId()).isEqualTo(EVENT_UUID);
    assertThat(entities.get(0).getMessageId()).isEqualTo(MESSAGE_UUID);
    assertThat(entities.get(0).getChatId()).isEqualTo(CHAT_UUID);
    assertThat(entities.get(0).getChatType()).isEqualTo(ChatType.GROUP);
    assertThat(entities.get(0).getChatName()).isEqualTo(CHAT_NAME);
    assertThat(entities.get(0).getRecipientUserId()).isEqualTo(RECIPIENT_UUID);
    assertThat(entities.get(0).getSenderUserId()).isEqualTo(SENDER_UUID);
    assertThat(entities.get(0).getSenderUsername()).isEqualTo(SENDER_USERNAME);
    assertThat(entities.get(0).getChannel()).isEqualTo(NotificationChannel.WEB_PUSH);
    assertThat(entities.get(0).getStatus()).isEqualTo(NotificationOutboxStatus.NEW);
    assertThat(entities.get(0).getAttempts()).isZero();
    assertThat(entities.get(0).getNextAttemptAt()).isEqualTo(CREATED_AT);
    assertThat(entities.get(0).getCreatedAt()).isEqualTo(CREATED_AT);

    assertThat(entities.get(1).getId()).isEqualTo(SECOND_OUTBOX_UUID);

    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldNotSaveWhenTasksAreEmpty() {
    adapter.saveAll(List.of());

    verifyNoInteractions(repository);
  }

  @Test
  void shouldReturnEmptyListWhenNoTasksAreAvailable() {
    when(repository.findAvailableBatch(10)).thenReturn(List.of());

    List<NotificationOutbox> result = adapter.claimBatch(10);

    assertThat(result).isEmpty();

    verify(repository).findAvailableBatch(10);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldClaimBatchAndPreserveOriginalOrder() {
    NotificationOutboxJpaEntity firstEntity = createEntity(OUTBOX_UUID);
    NotificationOutboxJpaEntity secondEntity = createEntity(SECOND_OUTBOX_UUID);

    when(repository.findAvailableBatch(10)).thenReturn(List.of(firstEntity, secondEntity));

    when(repository.markBatchAsProcessing(List.of(OUTBOX_UUID, SECOND_OUTBOX_UUID))).thenReturn(2);

    // Репозиторий возвращает сущности в обратном порядке.
    when(repository.findAllById(List.of(OUTBOX_UUID, SECOND_OUTBOX_UUID)))
        .thenReturn(List.of(secondEntity, firstEntity));

    List<NotificationOutbox> result = adapter.claimBatch(10);

    assertThat(result).hasSize(2);

    assertThat(result.get(0).getId()).isEqualTo(new NotificationOutboxId(OUTBOX_UUID));
    assertThat(result.get(1).getId()).isEqualTo(new NotificationOutboxId(SECOND_OUTBOX_UUID));

    assertThat(result.get(0).getEventId()).isEqualTo(new EventId(EVENT_UUID));
    assertThat(result.get(0).getMessageId()).isEqualTo(new MessageId(MESSAGE_UUID));
    assertThat(result.get(0).getChatId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.get(0).getChatType()).isEqualTo(ChatType.GROUP);
    assertThat(result.get(0).getChatName()).isEqualTo(CHAT_NAME);
    assertThat(result.get(0).getRecipientUserId()).isEqualTo(new UserId(RECIPIENT_UUID));
    assertThat(result.get(0).getSenderUserId()).isEqualTo(new UserId(SENDER_UUID));
    assertThat(result.get(0).getSenderUsername()).isEqualTo(SENDER_USERNAME);
    assertThat(result.get(0).getChannel()).isEqualTo(NotificationChannel.WEB_PUSH);

    verify(repository).findAvailableBatch(10);
    verify(repository).markBatchAsProcessing(List.of(OUTBOX_UUID, SECOND_OUTBOX_UUID));
    verify(repository).findAllById(List.of(OUTBOX_UUID, SECOND_OUTBOX_UUID));
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldThrowExceptionWhenNotAllTasksWereClaimed() {
    NotificationOutboxJpaEntity firstEntity = createEntity(OUTBOX_UUID);
    NotificationOutboxJpaEntity secondEntity = createEntity(SECOND_OUTBOX_UUID);

    when(repository.findAvailableBatch(10)).thenReturn(List.of(firstEntity, secondEntity));

    when(repository.markBatchAsProcessing(List.of(OUTBOX_UUID, SECOND_OUTBOX_UUID))).thenReturn(1);

    assertThatThrownBy(() -> adapter.claimBatch(10))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Not all notification outbox tasks were claimed");

    verify(repository).findAvailableBatch(10);
    verify(repository).markBatchAsProcessing(List.of(OUTBOX_UUID, SECOND_OUTBOX_UUID));
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldMarkTaskAsSent() {
    NotificationOutboxId id = new NotificationOutboxId(OUTBOX_UUID);

    when(repository.markAsSent(OUTBOX_UUID)).thenReturn(1);

    adapter.markAsSent(id);

    verify(repository).markAsSent(OUTBOX_UUID);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldThrowExceptionWhenTaskCouldNotBeMarkedAsSent() {
    NotificationOutboxId id = new NotificationOutboxId(OUTBOX_UUID);

    when(repository.markAsSent(OUTBOX_UUID)).thenReturn(0);

    assertThatThrownBy(() -> adapter.markAsSent(id))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Notification outbox task could not be marked as sent: " + OUTBOX_UUID);

    verify(repository).markAsSent(OUTBOX_UUID);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldScheduleRetry() {
    NotificationOutboxId id = new NotificationOutboxId(OUTBOX_UUID);

    when(repository.scheduleRetry(OUTBOX_UUID, NEXT_ATTEMPT_AT, ERROR)).thenReturn(1);

    adapter.scheduleRetry(id, NEXT_ATTEMPT_AT, ERROR);

    verify(repository).scheduleRetry(OUTBOX_UUID, NEXT_ATTEMPT_AT, ERROR);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldThrowExceptionWhenTaskCouldNotBeScheduledForRetry() {
    NotificationOutboxId id = new NotificationOutboxId(OUTBOX_UUID);

    when(repository.scheduleRetry(OUTBOX_UUID, NEXT_ATTEMPT_AT, ERROR)).thenReturn(0);

    assertThatThrownBy(() -> adapter.scheduleRetry(id, NEXT_ATTEMPT_AT, ERROR))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Notification outbox task could not be scheduled for retry: " + OUTBOX_UUID);

    verify(repository).scheduleRetry(OUTBOX_UUID, NEXT_ATTEMPT_AT, ERROR);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldMarkTaskAsDead() {
    NotificationOutboxId id = new NotificationOutboxId(OUTBOX_UUID);

    when(repository.markAsDead(OUTBOX_UUID, ERROR)).thenReturn(1);

    adapter.markAsDead(id, ERROR);

    verify(repository).markAsDead(OUTBOX_UUID, ERROR);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldThrowExceptionWhenTaskCouldNotBeMarkedAsDead() {
    NotificationOutboxId id = new NotificationOutboxId(OUTBOX_UUID);

    when(repository.markAsDead(OUTBOX_UUID, ERROR)).thenReturn(0);

    assertThatThrownBy(() -> adapter.markAsDead(id, ERROR))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Notification outbox task could not be marked as dead: " + OUTBOX_UUID);

    verify(repository).markAsDead(OUTBOX_UUID, ERROR);
    verifyNoMoreInteractions(repository);
  }

  private NotificationOutbox createTask(UUID id) {
    return NotificationOutbox.reconstitute(
        new NotificationOutboxId(id),
        new EventId(EVENT_UUID),
        new MessageId(MESSAGE_UUID),
        new ChatId(CHAT_UUID),
        ChatType.GROUP,
        CHAT_NAME,
        new UserId(RECIPIENT_UUID),
        new UserId(SENDER_UUID),
        SENDER_USERNAME,
        NotificationChannel.WEB_PUSH,
        NotificationOutboxStatus.NEW,
        0,
        CREATED_AT,
        null,
        CREATED_AT,
        null,
        null);
  }

  private NotificationOutboxJpaEntity createEntity(UUID id) {
    return new NotificationOutboxJpaEntity(
        id,
        EVENT_UUID,
        MESSAGE_UUID,
        CHAT_UUID,
        ChatType.GROUP,
        CHAT_NAME,
        RECIPIENT_UUID,
        SENDER_UUID,
        SENDER_USERNAME,
        NotificationChannel.WEB_PUSH,
        CREATED_AT);
  }
}
