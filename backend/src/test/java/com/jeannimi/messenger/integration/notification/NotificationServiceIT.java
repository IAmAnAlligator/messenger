package com.jeannimi.messenger.integration.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.application.notification.dto.MessageNotification;
import com.jeannimi.messenger.application.port.in.MessageNotificationUseCase;
import com.jeannimi.messenger.application.presence.service.UserPresenceService;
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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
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
      "file-storage.cleanup.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@Execution(ExecutionMode.SAME_THREAD)
class NotificationServiceIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(NotificationServiceIT.class);

  private static final UUID SENDER_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID RECIPIENT_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");

  private static final UUID OTHER_RECIPIENT_ID =
      UUID.fromString("10000000-0000-0000-0000-000000000003");

  private static final UUID CHAT_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final String[] LEGACY_SESSION_IDS = {"recipient-session", "sender-session"};

  @Autowired private MessageNotificationUseCase messageNotificationUseCase;

  @Autowired private UserPresenceService userPresenceService;

  private final Set<String> registeredSessionIds = ConcurrentHashMap.newKeySet();

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_notification_service_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @BeforeEach
  void setUp() {
    // Удаляем сессии, оставшиеся от предыдущих запусков старой версии тестов.
    for (String sessionId : LEGACY_SESSION_IDS) {
      userPresenceService.removeSession(sessionId);
    }

    cleanDatabase();

    insertUser(SENDER_ID, "sender1", "sender@example.com");
    insertUser(RECIPIENT_ID, "user001", "recipient@example.com");
    insertUser(OTHER_RECIPIENT_ID, "user002", "other@example.com");
  }

  @AfterEach
  void tearDownPresence() {
    registeredSessionIds.forEach(userPresenceService::removeSession);
    registeredSessionIds.clear();

    // Дополнительная очистка старых фиксированных идентификаторов.
    for (String sessionId : LEGACY_SESSION_IDS) {
      userPresenceService.removeSession(sessionId);
    }
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(NotificationServiceIT.class);
  }

  @Test
  void shouldEnqueueEmailForOfflineRecipient() {
    insertSettings(RECIPIENT_ID, false, false, true, false);

    notifyMessage(ChatType.PRIVATE, List.of(new UserId(RECIPIENT_ID)));

    assertOutboxContains(RECIPIENT_ID, NotificationChannel.EMAIL);
    assertOutboxCount(1);
  }

  @Test
  void shouldEnqueueWebPushForOnlineRecipient() {
    insertSettings(RECIPIENT_ID, true, false, false, false);
    registerOnlineUser(RECIPIENT_ID);

    notifyMessage(ChatType.PRIVATE, List.of(new UserId(RECIPIENT_ID)));

    assertOutboxContains(RECIPIENT_ID, NotificationChannel.WEB_PUSH);
    assertOutboxCount(1);
  }

  @Test
  void shouldNotEnqueueNotificationWhenOnlineRecipientIsViewingChat() {
    insertSettings(RECIPIENT_ID, true, false, true, false);

    String sessionId = registerOnlineUser(RECIPIENT_ID);

    userPresenceService.updatePresence(
        sessionId, new UserId(RECIPIENT_ID), new ChatId(CHAT_ID), true);

    assertThat(userPresenceService.isViewingChat(new UserId(RECIPIENT_ID), new ChatId(CHAT_ID)))
        .isTrue();

    notifyMessage(ChatType.PRIVATE, List.of(new UserId(RECIPIENT_ID)));

    assertOutboxCount(0);
  }

  @Test
  void shouldUseGroupChatSettingsForGroupNotification() {
    insertSettings(RECIPIENT_ID, false, true, false, false);
    registerOnlineUser(RECIPIENT_ID);

    notifyMessage(ChatType.GROUP, List.of(new UserId(RECIPIENT_ID)));

    assertOutboxContains(RECIPIENT_ID, NotificationChannel.WEB_PUSH);
    assertOutboxCount(1);
  }

  @Test
  void shouldNotUsePrivateChatSettingsForGroupNotification() {
    insertSettings(RECIPIENT_ID, true, false, false, false);
    registerOnlineUser(RECIPIENT_ID);

    notifyMessage(ChatType.GROUP, List.of(new UserId(RECIPIENT_ID)));

    assertOutboxCount(0);
  }

  @Test
  void shouldExcludeSenderFromNotificationRecipients() {
    insertSettings(SENDER_ID, true, false, true, false);
    insertSettings(RECIPIENT_ID, true, false, false, false);

    registerOnlineUser(SENDER_ID);
    registerOnlineUser(RECIPIENT_ID);

    notifyMessage(
        ChatType.PRIVATE,
        List.of(new UserId(SENDER_ID), new UserId(RECIPIENT_ID), new UserId(RECIPIENT_ID)));

    assertOutboxCount(1);
    assertOutboxContains(RECIPIENT_ID, NotificationChannel.WEB_PUSH);
    assertOutboxDoesNotContain(SENDER_ID);
  }

  @Test
  void shouldNotEnqueueNotificationWhenRecipientHasNoSettings() {
    registerOnlineUser(RECIPIENT_ID);

    notifyMessage(ChatType.PRIVATE, List.of(new UserId(RECIPIENT_ID)));

    assertOutboxCount(0);
  }

  @Test
  void shouldEnqueueNotificationsForMultipleRecipients() {
    insertSettings(RECIPIENT_ID, true, false, false, false);
    insertSettings(OTHER_RECIPIENT_ID, false, false, true, false);

    registerOnlineUser(RECIPIENT_ID);

    notifyMessage(
        ChatType.PRIVATE, List.of(new UserId(RECIPIENT_ID), new UserId(OTHER_RECIPIENT_ID)));

    assertOutboxCount(2);
    assertOutboxContains(RECIPIENT_ID, NotificationChannel.WEB_PUSH);
    assertOutboxContains(OTHER_RECIPIENT_ID, NotificationChannel.EMAIL);
  }

  @Test
  void shouldNotEnqueueEmailForOnlineRecipientWhenOnlyEmailIsEnabled() {
    insertSettings(RECIPIENT_ID, false, false, true, false);
    registerOnlineUser(RECIPIENT_ID);

    notifyMessage(ChatType.PRIVATE, List.of(new UserId(RECIPIENT_ID)));

    assertOutboxCount(0);
  }

  @Test
  void shouldNotEnqueueWebPushForOfflineRecipient() {
    insertSettings(RECIPIENT_ID, true, false, false, false);

    notifyMessage(ChatType.PRIVATE, List.of(new UserId(RECIPIENT_ID)));

    assertOutboxCount(0);
  }

  private String registerOnlineUser(UUID userId) {
    String sessionId = UUID.randomUUID().toString();

    userPresenceService.registerSession(sessionId, new UserId(userId));
    registeredSessionIds.add(sessionId);

    return sessionId;
  }

  private void notifyMessage(ChatType chatType, List<UserId> recipients) {
    MessageNotification notification =
        new MessageNotification(
            new EventId(UUID.randomUUID()),
            new MessageId(UUID.randomUUID()),
            new ChatId(CHAT_ID),
            chatType,
            chatType == ChatType.GROUP ? "Integration test group" : null,
            new UserId(SENDER_ID),
            "Sender",
            recipients);

    messageNotificationUseCase.notifyMessageReceived(notification);
  }

  private void insertUser(UUID id, String handle, String email) {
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

  private void insertSettings(
      UUID userId,
      boolean webPushPrivate,
      boolean webPushGroup,
      boolean emailPrivate,
      boolean emailGroup) {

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
        VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        """,
        userId,
        webPushPrivate,
        webPushGroup,
        emailPrivate,
        emailGroup);
  }

  private void assertOutboxCount(int expected) {
    Integer count =
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notification_outbox", Integer.class);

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
