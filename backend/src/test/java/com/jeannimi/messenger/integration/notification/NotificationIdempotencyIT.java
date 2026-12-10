package com.jeannimi.messenger.integration.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.application.notification.dto.MessageNotification;
import com.jeannimi.messenger.application.port.in.MessageNotificationUseCase;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.notification.NotificationChannel;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=false",
      "spring.kafka.listener.auto-startup=false",
      "app.notification.outbox.enabled=false",
      "file-storage.cleanup.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@Execution(ExecutionMode.SAME_THREAD)
class NotificationIdempotencyIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY =
      TestStorage.createFor(NotificationIdempotencyIT.class);

  private static final UUID CHAT_ID = UUID.fromString("50000000-0000-0000-0000-000000000001");

  private UUID senderId;
  private UUID firstRecipientId;
  private UUID secondRecipientId;

  @Autowired private MessageNotificationUseCase messageNotificationUseCase;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_notification_idempotency_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(NotificationIdempotencyIT.class);
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();

    senderId = UUID.randomUUID();
    firstRecipientId = UUID.randomUUID();
    secondRecipientId = UUID.randomUUID();

    insertUser(senderId, "sender@example.com");
    insertUser(firstRecipientId, "first@example.com");
    insertUser(secondRecipientId, "second@example.com");

    insertEmailSettings(firstRecipientId);
    insertEmailSettings(secondRecipientId);
  }

  @Test
  void shouldNotEnqueueDuplicateNotificationForSameEvent() {
    EventId eventId = new EventId(UUID.randomUUID());

    MessageNotification notification =
        createNotification(eventId, List.of(new UserId(firstRecipientId)));

    messageNotificationUseCase.notifyMessageReceived(notification);
    messageNotificationUseCase.notifyMessageReceived(notification);

    assertProcessedEventCount(1);
    assertOutboxCount(1);
    assertOutboxContains(firstRecipientId, NotificationChannel.EMAIL);
  }

  @Test
  void shouldIgnoreDuplicateEventEvenWhenRecipientsAreDifferent() {
    EventId eventId = new EventId(UUID.randomUUID());

    MessageNotification firstNotification =
        createNotification(eventId, List.of(new UserId(firstRecipientId)));

    MessageNotification duplicateNotification =
        createNotification(eventId, List.of(new UserId(secondRecipientId)));

    messageNotificationUseCase.notifyMessageReceived(firstNotification);
    messageNotificationUseCase.notifyMessageReceived(duplicateNotification);

    assertProcessedEventCount(1);
    assertOutboxCount(1);

    assertOutboxContains(firstRecipientId, NotificationChannel.EMAIL);
    assertOutboxDoesNotContain(secondRecipientId);
  }

  @Test
  void shouldProcessNotificationsForDifferentEventsIndependently() {
    EventId firstEventId = new EventId(UUID.randomUUID());
    EventId secondEventId = new EventId(UUID.randomUUID());

    MessageNotification firstNotification =
        createNotification(firstEventId, List.of(new UserId(firstRecipientId)));

    MessageNotification secondNotification =
        createNotification(secondEventId, List.of(new UserId(secondRecipientId)));

    messageNotificationUseCase.notifyMessageReceived(firstNotification);
    messageNotificationUseCase.notifyMessageReceived(secondNotification);

    assertProcessedEventCount(2);
    assertOutboxCount(2);

    assertOutboxContains(firstRecipientId, NotificationChannel.EMAIL);
    assertOutboxContains(secondRecipientId, NotificationChannel.EMAIL);
  }

  private MessageNotification createNotification(EventId eventId, List<UserId> recipients) {

    return new MessageNotification(
        eventId,
        new MessageId(UUID.randomUUID()),
        new ChatId(CHAT_ID),
        ChatType.PRIVATE,
        null,
        new UserId(senderId),
        "Sender",
        recipients);
  }

  private void insertUser(UUID id, String email) {
    String handle = UUID.randomUUID().toString().replace("-", "").substring(0, 7);

    jdbcTemplate.update(
        """
        INSERT INTO users (
            id,
            handle,
            username,
            email,
            password_hash,
            role,
            created_at
        )
        VALUES (?, ?, ?, ?, ?, 'USER', CURRENT_TIMESTAMP)
        """,
        id,
        handle,
        handle,
        email,
        "test-password-hash");
  }

  private void insertEmailSettings(UUID userId) {
    jdbcTemplate.update(
        """
        INSERT INTO user_notification_settings (
            user_id,
            web_push_private_chats_enabled,
            web_push_group_chats_enabled,
            email_private_chats_enabled,
            email_group_chats_enabled,
            created_at,
            updated_at
        )
        VALUES (?, false, false, true, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        """,
        userId);
  }

  private void assertProcessedEventCount(int expected) {
    Integer count =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM processed_notification_events
            """,
            Integer.class);

    assertThat(count).isEqualTo(expected);
  }

  private void assertOutboxCount(int expected) {
    Integer count =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM notification_outbox
            """,
            Integer.class);

    assertThat(count).isEqualTo(expected);
  }

  private void assertOutboxContains(UUID recipientId, NotificationChannel channel) {

    Integer count =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM notification_outbox
            WHERE recipient_user_id = ?
              AND channel = ?
              AND status = 'NEW'
            """,
            Integer.class,
            recipientId,
            channel.name());

    assertThat(count).isEqualTo(1);
  }

  private void assertOutboxDoesNotContain(UUID recipientId) {
    Integer count =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM notification_outbox
            WHERE recipient_user_id = ?
            """,
            Integer.class,
            recipientId);

    assertThat(count).isZero();
  }
}
