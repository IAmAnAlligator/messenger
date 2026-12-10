package com.jeannimi.messenger.integration.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.out.kafka.KafkaTopics;
import com.jeannimi.messenger.application.message.command.FileUploadCommand;
import com.jeannimi.messenger.application.message.service.MessageService;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.TestStorage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Comparator;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=true",
      "app.kafka.outbox-publisher.enabled=true",
      "spring.kafka.listener.auto-startup=true",
      "spring.kafka.admin.auto-create=true",
      "file-storage.cleanup.enabled=false",
      "spring.mail.host=localhost",
      "spring.mail.port=1025",
      "spring.mail.username=test",
      "spring.mail.password=test",
      "app.mail.from=test@example.com",
      "app.frontend-url=http://localhost:5173",
      "app.auth.cookie.secure=false",
      "security.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "security.access-expiration=900000",
      "security.refresh-expiration=2592000000",
      "app.web-push.enabled=false",
      "app.notification.outbox.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@Testcontainers
class FileDeletionKafkaIT extends AbstractPostgresIntegrationTest {

  private static final Instant BASE_TIME =
      Instant.parse("2026-01-01T10:00:00Z").truncatedTo(ChronoUnit.MICROS);

  private static final String TEST_KEY = Base64.getEncoder().encodeToString(new byte[32]);

  private static final byte[] TEST_FILE_CONTENT =
      "Kafka file deletion integration test".getBytes(StandardCharsets.UTF_8);

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(FileDeletionKafkaIT.class);

  @Container
  static final KafkaContainer KAFKA =
      new KafkaContainer(DockerImageName.parse("apache/kafka:3.8.0"));

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_file_deletion_kafka_it");

    registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);

    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());

    registry.add("encryption.messages.active-key-id", () -> 1);
    registry.add("encryption.messages.keys.1", () -> TEST_KEY);

    registry.add("encryption.files.active-key-id", () -> 1);
    registry.add("encryption.files.keys.1", () -> TEST_KEY);
  }

  @Autowired private MessageService messageService;

  @Autowired private JdbcTemplate jdbcTemplate;

  private UUID chatId;
  private UUID firstUserId;
  private UUID secondUserId;

  @BeforeEach
  void setUp() throws IOException {
    cleanDatabase();
    cleanStorage();

    firstUserId = insertUser();
    secondUserId = insertUser();

    chatId = insertChat();

    insertChatMember(chatId, firstUserId, "ADMIN");
    insertChatMember(chatId, secondUserId, "MEMBER");
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(FileDeletionKafkaIT.class);
  }

  @Test
  void deleteMessage_shouldPublishFileDeletionEventToKafkaAndDeletePhysicalFile()
      throws IOException {

    // Arrange: upload a file
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(TEST_FILE_CONTENT),
            "kafka-delete.txt",
            "text/plain",
            TEST_FILE_CONTENT.length);

    messageService.sendFile(new ChatId(chatId), new UserId(firstUserId), command);

    UUID messageId = findFileMessageId();

    String storageFileName = findStorageFileName(messageId);

    Path storedFile = STORAGE_DIRECTORY.resolve(storageFileName);

    assertThat(Files.exists(storedFile)).isTrue();

    // Act: delete the message
    messageService.deleteMessage(
        new ChatId(chatId), new MessageId(messageId), new UserId(firstUserId));

    // Assert: the event was saved with the expected Kafka topic
    String topic =
        jdbcTemplate.queryForObject(
            """
            SELECT topic
            FROM outbox_events
            WHERE event_type = 'FILE_DELETION_REQUESTED'
            ORDER BY created_at DESC
            LIMIT 1
            """,
            String.class);

    assertThat(topic).isEqualTo(KafkaTopics.FILE_DELETE);

    // Assert: the Kafka consumer eventually deletes the physical file
    await()
        .atMost(Duration.ofSeconds(20))
        .pollInterval(Duration.ofMillis(100))
        .untilAsserted(() -> assertThat(Files.exists(storedFile)).isFalse());

    assertThat(messageExists(messageId)).isFalse();
  }

  private UUID insertUser() {
    UUID id = UUID.randomUUID();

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
        VALUES (?, ?, ?, ?, ?, 'USER', ?)
        """,
        id,
        handle,
        "test-user",
        id + "@test.local",
        "test-password-hash",
        Timestamp.from(BASE_TIME));

    return id;
  }

  private UUID insertChat() {
    UUID id = UUID.randomUUID();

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
        VALUES (?, ?, 'GROUP', ?, NULL, NULL, 0)
        """,
        id,
        "Kafka file deletion test",
        Timestamp.from(BASE_TIME));

    return id;
  }

  private void insertChatMember(UUID chatId, UUID userId, String role) {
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
        VALUES (?, ?, ?, ?, ?, NULL)
        """,
        UUID.randomUUID(),
        chatId,
        userId,
        role,
        Timestamp.from(BASE_TIME));
  }

  private UUID findFileMessageId() {
    return jdbcTemplate.queryForObject(
        """
        SELECT id
        FROM messages
        WHERE chat_id = ?
          AND file_attachment_id IS NOT NULL
        """,
        UUID.class,
        chatId);
  }

  private String findStorageFileName(UUID messageId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT fa.storage_file_name
        FROM file_attachments fa
        JOIN messages m ON m.file_attachment_id = fa.id
        WHERE m.id = ?
        """,
        String.class,
        messageId);
  }

  private boolean messageExists(UUID messageId) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            """
            SELECT EXISTS (
                SELECT 1
                FROM messages
                WHERE id = ?
            )
            """,
            Boolean.class,
            messageId));
  }

  private void cleanStorage() throws IOException {
    if (!Files.exists(STORAGE_DIRECTORY)) {
      return;
    }

    try (var paths = Files.walk(STORAGE_DIRECTORY)) {
      for (Path path :
          paths
              .filter(path -> !path.equals(STORAGE_DIRECTORY))
              .sorted(Comparator.reverseOrder())
              .toList()) {
        Files.deleteIfExists(path);
      }
    }
  }
}
