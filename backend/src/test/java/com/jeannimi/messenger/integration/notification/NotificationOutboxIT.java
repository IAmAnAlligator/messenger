package com.jeannimi.messenger.integration.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.application.notification.dto.MessageNotification;
import com.jeannimi.messenger.application.notification.service.NotificationOutboxService;
import com.jeannimi.messenger.application.notification.service.NotificationOutboxWorker;
import com.jeannimi.messenger.application.port.out.notification.EmailNotificationPort;
import com.jeannimi.messenger.application.port.out.notification.WebPushNotificationPort;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.notification.NotificationChannel;
import com.jeannimi.messenger.domain.notification.NotificationOutboxStatus;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=false",
      "spring.kafka.listener.auto-startup=false",
      "app.notification.outbox.enabled=true",
      "file-storage.cleanup.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@Execution(ExecutionMode.SAME_THREAD)
class NotificationOutboxIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(NotificationOutboxIT.class);

  private static final UUID SENDER_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");

  private static final UUID RECIPIENT_ID = UUID.fromString("30000000-0000-0000-0000-000000000002");

  private static final UUID CHAT_ID = UUID.fromString("40000000-0000-0000-0000-000000000001");

  @Autowired private NotificationOutboxService notificationOutboxService;

  @Autowired private NotificationOutboxWorker notificationOutboxWorker;

  @MockitoBean private WebPushNotificationPort webPushNotificationPort;

  @MockitoBean private EmailNotificationPort emailNotificationPort;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_notification_outbox_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(NotificationOutboxIT.class);
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();

    insertUser(SENDER_ID, "sender1", "sender@example.com");
    insertUser(RECIPIENT_ID, "user001", "recipient@example.com");
  }

  @Test
  void shouldMarkWebPushAsSentAfterSuccessfulDelivery() {
    enqueue(NotificationChannel.WEB_PUSH);

    notificationOutboxWorker.processPendingNotifications();

    assertOutboxStatus(NotificationChannel.WEB_PUSH, NotificationOutboxStatus.SENT);
    assertOutboxAttempts(NotificationChannel.WEB_PUSH, 1);

    verify(webPushNotificationPort).send(any(MessageNotification.class));
    verifyNoInteractions(emailNotificationPort);
  }

  @Test
  void shouldMarkEmailAsSentAfterSuccessfulDelivery() {
    enqueue(NotificationChannel.EMAIL);

    notificationOutboxWorker.processPendingNotifications();

    assertOutboxStatus(NotificationChannel.EMAIL, NotificationOutboxStatus.SENT);
    assertOutboxAttempts(NotificationChannel.EMAIL, 1);

    verify(emailNotificationPort).send(any(MessageNotification.class));
    verifyNoInteractions(webPushNotificationPort);
  }

  @Test
  void shouldScheduleRetryWhenWebPushDeliveryFails() {
    doThrow(new RuntimeException("Web Push delivery failed"))
        .when(webPushNotificationPort)
        .send(any(MessageNotification.class));

    enqueue(NotificationChannel.WEB_PUSH);

    notificationOutboxWorker.processPendingNotifications();

    assertOutboxStatus(NotificationChannel.WEB_PUSH, NotificationOutboxStatus.RETRY);
    assertOutboxAttempts(NotificationChannel.WEB_PUSH, 1);
    assertLastErrorContains("Web Push delivery failed");
    assertNextAttemptIsInFuture();

    verify(webPushNotificationPort).send(any(MessageNotification.class));
    verifyNoInteractions(emailNotificationPort);
  }

  @Test
  void shouldMarkWebPushAsDeadAfterSecondFailedAttempt() {
    doThrow(new RuntimeException("Web Push delivery failed"))
        .when(webPushNotificationPort)
        .send(any(MessageNotification.class));

    enqueue(NotificationChannel.WEB_PUSH);

    // Первая попытка: задача переводится в RETRY.
    notificationOutboxWorker.processPendingNotifications();

    assertOutboxStatus(NotificationChannel.WEB_PUSH, NotificationOutboxStatus.RETRY);
    assertOutboxAttempts(NotificationChannel.WEB_PUSH, 1);

    // Делаем задачу доступной для повторной обработки.
    makeRetryAvailable();

    // Вторая попытка: задача переводится в DEAD.
    notificationOutboxWorker.processPendingNotifications();

    assertOutboxStatus(NotificationChannel.WEB_PUSH, NotificationOutboxStatus.DEAD);
    assertOutboxAttempts(NotificationChannel.WEB_PUSH, 2);
    assertLastErrorContains("Web Push delivery failed");

    verify(webPushNotificationPort, org.mockito.Mockito.times(2))
        .send(any(MessageNotification.class));
    verifyNoInteractions(emailNotificationPort);
  }

  @Test
  void shouldMarkEmailAsDeadWhenDeliveryFails() {
    doThrow(new RuntimeException("Email delivery failed"))
        .when(emailNotificationPort)
        .send(any(MessageNotification.class));

    enqueue(NotificationChannel.EMAIL);

    notificationOutboxWorker.processPendingNotifications();

    assertOutboxStatus(NotificationChannel.EMAIL, NotificationOutboxStatus.DEAD);
    assertOutboxAttempts(NotificationChannel.EMAIL, 1);
    assertLastErrorContains("Email delivery failed");

    verify(emailNotificationPort).send(any(MessageNotification.class));
    verifyNoInteractions(webPushNotificationPort);
  }

  @Test
  void shouldNotProcessTaskThatIsNotAvailableYet() {
    enqueue(NotificationChannel.WEB_PUSH);

    // Сначала забираем задачу и переводим её в PROCESSING.
    var claimed = notificationOutboxService.claimBatch(1);

    assertThat(claimed).hasSize(1);

    // Повторный claim не должен забрать ещё не истёкшую PROCESSING-задачу.
    var secondClaim = notificationOutboxService.claimBatch(1);

    assertThat(secondClaim).isEmpty();
    assertOutboxStatus(NotificationChannel.WEB_PUSH, NotificationOutboxStatus.PROCESSING);
    assertOutboxAttempts(NotificationChannel.WEB_PUSH, 1);

    verifyNoInteractions(webPushNotificationPort, emailNotificationPort);
  }

  private void enqueue(NotificationChannel channel) {
    notificationOutboxService.enqueue(createNotification(), channel);
  }

  private MessageNotification createNotification() {
    return new MessageNotification(
        new EventId(UUID.randomUUID()),
        new MessageId(UUID.randomUUID()),
        new ChatId(CHAT_ID),
        ChatType.PRIVATE,
        null,
        new UserId(SENDER_ID),
        "Sender",
        List.of(new UserId(RECIPIENT_ID)));
  }

  private void makeRetryAvailable() {
    jdbcTemplate.update(
        """
        UPDATE notification_outbox
        SET next_attempt_at = CURRENT_TIMESTAMP - INTERVAL '1 second'
        WHERE channel = ?
        """,
        NotificationChannel.WEB_PUSH.name());
  }

  private void assertOutboxStatus(
      NotificationChannel channel, NotificationOutboxStatus expectedStatus) {

    String status =
        jdbcTemplate.queryForObject(
            """
            SELECT status
            FROM notification_outbox
            WHERE channel = ?
            """,
            String.class,
            channel.name());

    assertThat(status).isEqualTo(expectedStatus.name());
  }

  private void assertOutboxAttempts(NotificationChannel channel, int expectedAttempts) {
    Integer attempts =
        jdbcTemplate.queryForObject(
            """
            SELECT attempts
            FROM notification_outbox
            WHERE channel = ?
            """,
            Integer.class,
            channel.name());

    assertThat(attempts).isEqualTo(expectedAttempts);
  }

  private void assertLastErrorContains(String expectedText) {
    String lastError =
        jdbcTemplate.queryForObject(
            """
            SELECT last_error
            FROM notification_outbox
            """,
            String.class);

    assertThat(lastError).contains(expectedText);
  }

  private void assertNextAttemptIsInFuture() {
    Boolean isInFuture =
        jdbcTemplate.queryForObject(
            """
            SELECT next_attempt_at > CURRENT_TIMESTAMP
            FROM notification_outbox
            """,
            Boolean.class);

    assertThat(isInFuture).isTrue();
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
}
