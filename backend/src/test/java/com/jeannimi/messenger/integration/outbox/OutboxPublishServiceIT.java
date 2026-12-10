package com.jeannimi.messenger.integration.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.application.message.service.MessageService;
import com.jeannimi.messenger.application.outbox.service.OutboxPublishService;
import com.jeannimi.messenger.application.port.out.messaging.MessageBrokerPort;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=true",
      "app.kafka.outbox-publisher.enabled=false",
      "spring.kafka.listener.auto-startup=false",
      "spring.kafka.admin.auto-create=false",
      "file-storage.cleanup.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
class OutboxPublishServiceIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(OutboxPublishServiceIT.class);

  private static final UUID SENDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final UUID RECIPIENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

  private static final UUID CHAT_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

  private static final UUID SENDER_MEMBER_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000004");

  private static final UUID RECIPIENT_MEMBER_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000005");

  @Autowired private OutboxPublishService outboxPublishService;

  @Autowired private MessageService messageService;

  @MockitoBean private MessageBrokerPort messageBroker;

  @MockitoBean private KafkaAdmin kafkaAdmin;

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_outbox_publish_service_it");

    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
    createPrivateChatFixture();
    reset(messageBroker);
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(OutboxPublishServiceIT.class);
  }

  @Test
  void shouldScheduleRetryWhenKafkaPublicationFails() {
    createMessage();

    doThrow(new RuntimeException("Kafka is unavailable"))
        .when(messageBroker)
        .publish(anyString(), any(), any(), anyString(), anyString());

    Instant before = Instant.now();

    outboxPublishService.publishBatch();

    Instant after = Instant.now();

    OutboxRow event = findOutboxEvent();

    assertThat(event.status()).isEqualTo("NEW");
    assertThat(event.attemptCount()).isEqualTo(1);

    assertThat(event.nextAttemptAt()).isBetween(before.plusSeconds(5), after.plusSeconds(5));

    verify(messageBroker).publish(anyString(), any(), any(), anyString(), anyString());
  }

  @Test
  void shouldRetryPublicationAndMarkEventAsSent() {
    createMessage();

    doThrow(new RuntimeException("Kafka is unavailable"))
        .when(messageBroker)
        .publish(anyString(), any(), any(), anyString(), anyString());

    // Первая попытка завершается ошибкой.
    outboxPublishService.publishBatch();

    OutboxRow eventAfterFailure = findOutboxEvent();

    assertThat(eventAfterFailure.status()).isEqualTo("NEW");
    assertThat(eventAfterFailure.attemptCount()).isEqualTo(1);

    // Делаем событие доступным для повторной публикации.
    jdbcTemplate.update(
        """
        UPDATE outbox_events
        SET next_attempt_at = CURRENT_TIMESTAMP - INTERVAL '1 second'
        WHERE aggregate_id = ?
        """,
        CHAT_ID);

    // Убираем настройку, имитирующую ошибку Kafka.
    reset(messageBroker);

    // Вторая попытка завершается успешно.
    outboxPublishService.publishBatch();

    OutboxRow eventAfterRetry = findOutboxEvent();

    assertThat(eventAfterRetry.status()).isEqualTo("SENT");
    assertThat(eventAfterRetry.attemptCount()).isEqualTo(1);

    verify(messageBroker).publish(anyString(), any(), any(), anyString(), anyString());
  }

  @Test
  void shouldMarkEventAsFailedAfterMaximumAttempts() {
    createMessage();

    // Подготавливаем событие к десятой попытке.
    jdbcTemplate.update(
        """
        UPDATE outbox_events
        SET attempt_count = 9,
            next_attempt_at = CURRENT_TIMESTAMP - INTERVAL '1 second'
        WHERE aggregate_id = ?
        """,
        CHAT_ID);

    doThrow(new RuntimeException("Kafka is unavailable"))
        .when(messageBroker)
        .publish(anyString(), any(), any(), anyString(), anyString());

    outboxPublishService.publishBatch();

    OutboxRow event = findOutboxEvent();

    assertThat(event.status()).isEqualTo("FAILED");
    assertThat(event.attemptCount()).isEqualTo(10);

    verify(messageBroker).publish(anyString(), any(), any(), anyString(), anyString());
  }

  private void createMessage() {
    messageService.sendMessage(new ChatId(CHAT_ID), new UserId(SENDER_ID), "Test message");
  }

  private void createPrivateChatFixture() {
    insertUser(SENDER_ID, "sender1", "Sender", "sender@test.com");

    insertUser(RECIPIENT_ID, "recip01", "Recipient", "recipient@test.com");

    insertPrivateChat();

    insertChatMember(SENDER_MEMBER_ID, SENDER_ID, "ADMIN");

    insertChatMember(RECIPIENT_MEMBER_ID, RECIPIENT_ID, "MEMBER");
  }

  private void insertUser(UUID id, String handle, String username, String email) {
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
        VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
        """,
        id,
        handle,
        username,
        email,
        "$2a$10$testPasswordHash",
        "USER");
  }

  private void insertPrivateChat() {
    jdbcTemplate.update(
        """
        INSERT INTO chats (
            id,
            name,
            type,
            created_at,
            last_message_at,
            private_key,
            version
        )
        VALUES (?, NULL, 'PRIVATE', CURRENT_TIMESTAMP, NULL, ?, 0)
        """,
        CHAT_ID,
        SENDER_ID + "_" + RECIPIENT_ID);
  }

  private void insertChatMember(UUID id, UUID userId, String role) {
    jdbcTemplate.update(
        """
        INSERT INTO chat_members (
            id,
            chat_id,
            user_id,
            role,
            joined_at,
            last_read_message_id
        )
        VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, NULL)
        """,
        id,
        CHAT_ID,
        userId,
        role);
  }

  private OutboxRow findOutboxEvent() {
    return jdbcTemplate.queryForObject(
        """
            SELECT status, attempt_count, next_attempt_at
            FROM outbox_events
            WHERE aggregate_id = ?
            ORDER BY created_at DESC
            LIMIT 1
            """,
        (rs, rowNum) ->
            new OutboxRow(
                rs.getString("status"),
                rs.getInt("attempt_count"),
                rs.getTimestamp("next_attempt_at").toInstant()),
        CHAT_ID);
  }

  private record OutboxRow(String status, int attemptCount, Instant nextAttemptAt) {}
}
