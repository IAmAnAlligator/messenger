package com.jeannimi.messenger.integration.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.application.common.pagination.Cursor;
import com.jeannimi.messenger.application.common.pagination.CursorPageQuery;
import com.jeannimi.messenger.application.common.pagination.CursorPageResult;
import com.jeannimi.messenger.application.exception.ForbiddenException;
import com.jeannimi.messenger.application.exception.NotFoundException;
import com.jeannimi.messenger.application.message.command.FileUploadCommand;
import com.jeannimi.messenger.application.message.dto.FileDownloadResult;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import com.jeannimi.messenger.application.message.service.MessageServiceImpl;
import com.jeannimi.messenger.application.port.out.security.MessageEncryptionPort;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.exception.MessageException;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.TestStorage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=false",
      "spring.kafka.listener.auto-startup=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
class MessageServiceImplIT extends AbstractPostgresIntegrationTest {

  private static final Instant BASE_TIME =
      Instant.parse("2026-01-01T10:00:00Z").truncatedTo(ChronoUnit.MICROS);

  private static final String TEST_KEY = Base64.getEncoder().encodeToString(new byte[32]);

  private static final byte[] TEST_PNG =
      Base64.getDecoder()
          .decode(
              "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/"
                  + "l2cAAAAASUVORK5CYII=");

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(MessageServiceImplIT.class);

  @DynamicPropertySource
  static void configureEncryptionProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_message_service_it");
    registry.add("encryption.messages.active-key-id", () -> 1);
    registry.add("encryption.messages.keys.1", () -> TEST_KEY);

    registry.add("encryption.files.active-key-id", () -> 1);
    registry.add("encryption.files.keys.1", () -> TEST_KEY);

    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @Autowired private MessageServiceImpl messageService;

  @Autowired private MessageEncryptionPort messageEncryptionPort;

  private UUID chatId;
  private UUID firstUserId;
  private UUID secondUserId;

  @BeforeEach
  void setUp() {

    cleanDatabase();

    firstUserId = insertUser();
    secondUserId = insertUser();

    chatId = insertChat();

    insertChatMember(chatId, firstUserId, "ADMIN", null);
    insertChatMember(chatId, secondUserId, "MEMBER", null);
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(MessageServiceImplIT.class);
  }

  // -------------------------------------------------------------------------
  // markAsRead
  // -------------------------------------------------------------------------

  @Test
  void markAsRead_shouldUpdateLastReadMessageAndCreateOutboxEvent() {
    // Arrange
    UUID messageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    // Act
    messageService.markAsRead(
        new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId));

    // Assert
    assertThat(findLastReadMessageId(chatId, secondUserId)).isEqualTo(messageId);

    assertThat(countOutboxEvents(chatId, "MESSAGE_READ")).isEqualTo(1);
  }

  @Test
  void markAsRead_shouldNotCreateOutboxEvent_whenUserReadsOwnMessage() {
    // Arrange
    UUID messageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    // Act
    messageService.markAsRead(
        new ChatId(chatId), new MessageId(messageId), new UserId(firstUserId));

    // Assert
    assertThat(findLastReadMessageId(chatId, firstUserId)).isNull();

    assertThat(countOutboxEvents(chatId, "MESSAGE_READ")).isZero();
  }

  // -------------------------------------------------------------------------
  // deleteMessage
  // -------------------------------------------------------------------------

  @Test
  void deleteMessage_shouldDeleteMessageUpdateLastReadAndCreateOutboxEvent() {
    // Arrange
    UUID previousMessageId = insertMessage(chatId, secondUserId, BASE_TIME.plusSeconds(1));

    UUID messageToDeleteId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(2));

    updateLastReadMessageId(chatId, secondUserId, messageToDeleteId);

    // Act
    messageService.deleteMessage(
        new ChatId(chatId), new MessageId(messageToDeleteId), new UserId(firstUserId));

    // Assert
    assertThat(messageExists(messageToDeleteId)).isFalse();

    assertThat(findLastReadMessageId(chatId, secondUserId)).isEqualTo(previousMessageId);

    assertThat(countOutboxEvents(chatId, "MESSAGE_DELETED")).isEqualTo(1);
  }

  @Test
  void deleteMessage_shouldThrowForbiddenException_whenUserIsNotChatMember() {
    // Arrange
    UUID outsiderId = insertUser();

    UUID messageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    // Act & Assert
    assertThatThrownBy(
            () ->
                messageService.deleteMessage(
                    new ChatId(chatId), new MessageId(messageId), new UserId(outsiderId)))
        .isInstanceOf(ForbiddenException.class);

    assertThat(messageExists(messageId)).isTrue();

    assertThat(countOutboxEvents(chatId, "MESSAGE_DELETED")).isZero();
  }

  @Test
  void deleteMessage_shouldCreateFileDeletionEvent_whenMessageHasAttachment() {
    // Arrange
    UUID messageId = sendTestImage();

    UUID attachmentId =
        jdbcTemplate.queryForObject(
            """
        SELECT file_attachment_id
        FROM messages
        WHERE id = ?
        """,
            UUID.class,
            messageId);

    // Act
    messageService.deleteMessage(
        new ChatId(chatId), new MessageId(messageId), new UserId(firstUserId));

    // Assert
    assertThat(messageExists(messageId)).isFalse();

    assertThat(countOutboxEvents(chatId, "MESSAGE_DELETED")).isEqualTo(1);

    assertThat(countOutboxEvents(attachmentId, "FILE_DELETION_REQUESTED")).isEqualTo(1);
  }

  @Test
  void deleteAllByChat_shouldDeleteMessagesAndAttachmentsAndPublishFileDeletionEvents() {
    // Arrange
    insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    UUID fileMessageId = sendTestImage();

    UUID attachmentId =
        jdbcTemplate.queryForObject(
            """
        SELECT file_attachment_id
        FROM messages
        WHERE id = ?
        """,
            UUID.class,
            fileMessageId);

    // Act
    messageService.deleteAllByChat(new ChatId(chatId));

    // Assert
    assertThat(countMessages(chatId)).isZero();

    assertThat(fileAttachmentExists(attachmentId)).isFalse();

    assertThat(countOutboxEvents(attachmentId, "FILE_DELETION_REQUESTED")).isEqualTo(1);
  }

  // -------------------------------------------------------------------------
  // sendMessage
  // -------------------------------------------------------------------------

  @Test
  void sendMessage_shouldSaveMessageAndCreateOutboxEvent() {
    // Arrange
    String content = "Hello integration test";

    // Act
    messageService.sendMessage(new ChatId(chatId), new UserId(firstUserId), content);

    // Assert
    assertThat(countMessages(chatId)).isEqualTo(1);

    assertThat(countOutboxEvents(chatId, "MESSAGE_CREATED")).isEqualTo(1);

    String encryptedContent =
        jdbcTemplate.queryForObject(
            """
        SELECT encrypted_content
        FROM messages
        WHERE chat_id = ?
        """,
            String.class,
            chatId);

    assertThat(encryptedContent).isNotBlank();

    assertThat(messageEncryptionPort.decrypt(encryptedContent)).isEqualTo(content);
  }

  // -------------------------------------------------------------------------
  // getMessage
  // -------------------------------------------------------------------------

  @Test
  void getMessage_shouldReturnMessage_whenUserIsChatMember() {
    // Arrange
    UUID messageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    // Act
    var result =
        messageService.getMessage(
            new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId));

    // Assert
    assertThat(result).isNotNull();
  }

  @Test
  void getMessage_shouldThrowForbiddenException_whenUserIsNotChatMember() {
    // Arrange
    UUID outsiderId = insertUser();

    UUID messageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    // Act & Assert
    assertThatThrownBy(
            () ->
                messageService.getMessage(
                    new ChatId(chatId), new MessageId(messageId), new UserId(outsiderId)))
        .isInstanceOf(ForbiddenException.class);
  }

  @Test
  void getMessage_shouldThrowNotFoundException_whenMessageDoesNotExist() {
    // Arrange
    UUID messageId = UUID.randomUUID();

    // Act & Assert
    assertThatThrownBy(
            () ->
                messageService.getMessage(
                    new ChatId(chatId), new MessageId(messageId), new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  // -------------------------------------------------------------------------
  // getMessages
  // -------------------------------------------------------------------------

  @Test
  void getMessages_shouldReturnFirstPageAndNextCursor_whenMoreMessagesExist() {
    // Arrange
    insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));
    insertMessage(chatId, secondUserId, BASE_TIME.plusSeconds(2));
    insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(3));

    var query = new CursorPageQuery<MessageId>(null, null, 2);

    // Act
    var result = messageService.getMessages(new ChatId(chatId), new UserId(firstUserId), query);

    // Assert
    assertThat(result).isNotNull();

    assertThat(result.hasNext()).isTrue();

    assertThat(result.nextCursor()).isNotNull();
  }

  @Test
  void getMessages_shouldReturnLastPage_whenNoMoreMessagesExist() {
    // Arrange
    insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));
    insertMessage(chatId, secondUserId, BASE_TIME.plusSeconds(2));

    var query = new CursorPageQuery<MessageId>(null, null, 10);

    // Act
    var result = messageService.getMessages(new ChatId(chatId), new UserId(firstUserId), query);

    // Assert
    assertThat(result).isNotNull();

    assertThat(result.hasNext()).isFalse();

    assertThat(result.nextCursor()).isNull();
  }

  @Test
  void getMessages_shouldThrowForbiddenException_whenUserIsNotChatMember() {
    // Arrange
    UUID outsiderId = insertUser();

    var query = new CursorPageQuery<MessageId>(null, null, 10);

    // Act & Assert
    assertThatThrownBy(
            () -> messageService.getMessages(new ChatId(chatId), new UserId(outsiderId), query))
        .isInstanceOf(ForbiddenException.class);
  }

  // -------------------------------------------------------------------------
  // sendFile
  // -------------------------------------------------------------------------

  @Test
  void sendFile_shouldSaveFileMessageAndCreateOutboxEvent() {
    // Arrange
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(TEST_PNG), "test.png", "image/png", TEST_PNG.length);

    // Act
    var result = messageService.sendFile(new ChatId(chatId), new UserId(firstUserId), command);

    // Assert
    assertThat(result).isNotNull();

    assertThat(countMessages(chatId)).isEqualTo(1);

    assertThat(countFileAttachmentsByChat(chatId)).isEqualTo(1);

    assertThat(countOutboxEvents(chatId, "MESSAGE_CREATED")).isEqualTo(1);
  }

  @Test
  void sendFile_shouldThrowException_whenFileIsNull() {
    // Act & Assert
    assertThatThrownBy(
            () -> messageService.sendFile(new ChatId(chatId), new UserId(firstUserId), null))
        .isInstanceOf(MessageException.class);

    assertThat(countMessages(chatId)).isZero();

    assertThat(countFileAttachmentsByChat(chatId)).isZero();
  }

  @Test
  void sendFile_shouldThrowException_whenFileSizeIsZero() {
    // Arrange
    FileUploadCommand command =
        new FileUploadCommand(new ByteArrayInputStream(new byte[0]), "empty.txt", "text/plain", 0);

    // Act & Assert
    assertThatThrownBy(
            () -> messageService.sendFile(new ChatId(chatId), new UserId(firstUserId), command))
        .isInstanceOf(MessageException.class);

    assertThat(countMessages(chatId)).isZero();

    assertThat(countFileAttachmentsByChat(chatId)).isZero();
  }

  @Test
  void sendFile_shouldThrowException_whenFileIsTooLarge() {
    // Arrange
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1}),
            "large.txt",
            "text/plain",
            10L * 1024 * 1024 + 1);

    // Act & Assert
    assertThatThrownBy(
            () -> messageService.sendFile(new ChatId(chatId), new UserId(firstUserId), command))
        .isInstanceOf(MessageException.class);

    assertThat(countMessages(chatId)).isZero();

    assertThat(countFileAttachmentsByChat(chatId)).isZero();
  }

  @Test
  void sendFile_shouldSanitizeFileName() {
    // Arrange
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1, 2, 3}), "../folder/test.txt", "text/plain", 3);

    // Act
    messageService.sendFile(new ChatId(chatId), new UserId(firstUserId), command);

    // Assert
    String fileName =
        jdbcTemplate.queryForObject(
            """
        SELECT fa.original_file_name
        FROM file_attachments fa
        JOIN messages m ON m.file_attachment_id = fa.id
        WHERE m.chat_id = ?
        """,
            String.class,
            chatId);

    assertThat(fileName).isEqualTo("test.txt");
  }

  // -------------------------------------------------------------------------
  // getFile
  // -------------------------------------------------------------------------

  @Test
  void getFile_shouldReturnOriginalFile_whenUserIsChatMember() throws IOException {
    // Arrange
    UUID messageId = sendTestImage();

    // Act
    FileDownloadResult result =
        messageService.getFile(
            new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId));

    // Assert
    assertThat(result).isNotNull();

    assertThat(result.fileName()).isEqualTo("test.png");

    try (var inputStream = result.inputStream()) {
      assertThat(inputStream.readAllBytes()).isNotEmpty();
    }
  }

  @Test
  void getFile_shouldThrowNotFoundException_whenMessageHasNoAttachment() {
    // Arrange
    UUID messageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    // Act & Assert
    assertThatThrownBy(
            () ->
                messageService.getFile(
                    new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void getFile_shouldThrowForbiddenException_whenUserIsNotChatMember() {
    // Arrange
    UUID outsiderId = insertUser();
    UUID messageId = sendTestImage();

    // Act & Assert
    assertThatThrownBy(
            () ->
                messageService.getFile(
                    new ChatId(chatId), new MessageId(messageId), new UserId(outsiderId)))
        .isInstanceOf(ForbiddenException.class);
  }

  @Test
  void sendFile_shouldStoreEncryptedFileOnDiskAndOnlyMetadataInDatabase() throws IOException {
    // Arrange
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(TEST_PNG), "test.png", "image/png", TEST_PNG.length);

    // Act
    var messageResult =
        messageService.sendFile(new ChatId(chatId), new UserId(firstUserId), command);

    // Assert: message and attachment were persisted
    assertThat(messageResult).isNotNull();
    assertThat(countMessages(chatId)).isEqualTo(1);
    assertThat(countFileAttachmentsByChat(chatId)).isEqualTo(1);

    // Read attachment metadata from PostgreSQL
    Map<String, Object> attachment =
        jdbcTemplate.queryForMap(
            """
            SELECT fa.id,
                   fa.original_file_name,
                   fa.storage_file_name,
                   fa.content_type,
                   fa.size
            FROM file_attachments fa
            JOIN messages m ON m.file_attachment_id = fa.id
            WHERE m.chat_id = ?
            """,
            chatId);

    assertThat(attachment.get("original_file_name")).isEqualTo("test.png");
    assertThat(attachment.get("size")).isEqualTo((long) TEST_PNG.length);

    UUID attachmentId = (UUID) attachment.get("id");
    String storageFileName = (String) attachment.get("storage_file_name");

    assertThat(attachmentId).isNotNull();
    assertThat(storageFileName).isNotBlank();

    // Verify that the database contains metadata, not file content
    Integer contentColumnsCount =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'file_attachments'
              AND column_name IN ('content', 'file_content', 'encrypted_content')
            """,
            Integer.class);

    assertThat(contentColumnsCount).isZero();

    // Verify that the physical file exists
    Path storedFile = STORAGE_DIRECTORY.resolve(storageFileName);

    assertThat(Files.exists(storedFile)).isTrue();

    // Verify that the physical file contains encrypted data
    byte[] encryptedContent = Files.readAllBytes(storedFile);

    assertThat(encryptedContent).isNotEmpty().isNotEqualTo(TEST_PNG);

    assertThat(containsSequence(encryptedContent, TEST_PNG)).isFalse();

    // Verify that the original content can be downloaded and decrypted
    FileDownloadResult downloadResult =
        messageService.getFile(
            new ChatId(chatId),
            new MessageId(
                jdbcTemplate.queryForObject(
                    """
                    SELECT id
                    FROM messages
                    WHERE chat_id = ?
                    """,
                    UUID.class,
                    chatId)),
            new UserId(secondUserId));

    assertThat(downloadResult.fileName()).isEqualTo("test.png");

    try (var inputStream = downloadResult.inputStream()) {
      assertThat(inputStream.readAllBytes()).containsExactly(TEST_PNG);
    }
  }

  private boolean containsSequence(byte[] source, byte[] target) {
    if (target.length == 0 || target.length > source.length) {
      return false;
    }

    for (int i = 0; i <= source.length - target.length; i++) {
      boolean matches = true;

      for (int j = 0; j < target.length; j++) {
        if (source[i + j] != target[j]) {
          matches = false;
          break;
        }
      }

      if (matches) {
        return true;
      }
    }

    return false;
  }

  // -------------------------------------------------------------------------
  // getThumbnail
  // -------------------------------------------------------------------------

  @Test
  void getThumbnail_shouldReturnThumbnail_whenImageHasThumbnail() throws IOException {
    // Arrange
    UUID messageId = sendTestImage();

    // Act
    FileDownloadResult result =
        messageService.getThumbnail(
            new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId));

    // Assert
    assertThat(result).isNotNull();

    assertThat(result.fileName()).isEqualTo("thumbnail.png");

    assertThat(result.contentType()).isEqualTo("image/png");

    try (var inputStream = result.inputStream()) {
      assertThat(inputStream.readAllBytes()).isNotEmpty();
    }
  }

  @Test
  void getThumbnail_shouldThrowNotFoundException_whenMessageHasNoAttachment() {
    // Arrange
    UUID messageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    // Act & Assert
    assertThatThrownBy(
            () ->
                messageService.getThumbnail(
                    new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void getMessages_shouldReturnAllMessagesWithoutDuplicates_whenFetchingThreePages() {

    UUID firstMessageId = insertMessage(chatId, firstUserId, BASE_TIME);

    UUID secondMessageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(1));

    UUID thirdMessageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(2));

    UUID fourthMessageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(3));

    UUID fifthMessageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(4));

    UUID sixthMessageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(5));

    UUID seventhMessageId = insertMessage(chatId, firstUserId, BASE_TIME.plusSeconds(6));

    int pageSize = 3;

    // First page
    CursorPageResult<MessageResult, MessageId> firstPage =
        messageService.getMessages(
            new ChatId(chatId),
            new UserId(firstUserId),
            new CursorPageQuery<>(null, null, pageSize));

    assertThat(firstPage.content()).hasSize(3);
    assertThat(firstPage.hasNext()).isTrue();
    assertThat(firstPage.nextCursor()).isNotNull();

    // Second page
    Cursor<MessageId> firstCursor = firstPage.nextCursor();

    CursorPageResult<MessageResult, MessageId> secondPage =
        messageService.getMessages(
            new ChatId(chatId),
            new UserId(firstUserId),
            new CursorPageQuery<>(firstCursor.id(), firstCursor.time(), pageSize));

    assertThat(secondPage.content()).hasSize(3);
    assertThat(secondPage.hasNext()).isTrue();
    assertThat(secondPage.nextCursor()).isNotNull();

    // Third page
    Cursor<MessageId> secondCursor = secondPage.nextCursor();

    CursorPageResult<MessageResult, MessageId> thirdPage =
        messageService.getMessages(
            new ChatId(chatId),
            new UserId(firstUserId),
            new CursorPageQuery<>(secondCursor.id(), secondCursor.time(), pageSize));

    assertThat(thirdPage.content()).hasSize(1);
    assertThat(thirdPage.hasNext()).isFalse();
    assertThat(thirdPage.nextCursor()).isNull();

    // Verify that all messages were received exactly once
    List<UUID> actualIds =
        Stream.of(firstPage, secondPage, thirdPage)
            .flatMap(page -> page.content().stream())
            .map(MessageResult::id)
            .map(MessageId::value)
            .toList();

    List<UUID> expectedIds =
        List.of(
            seventhMessageId,
            sixthMessageId,
            fifthMessageId,
            fourthMessageId,
            thirdMessageId,
            secondMessageId,
            firstMessageId);

    assertThat(actualIds).hasSize(7).doesNotHaveDuplicates().containsExactlyElementsOf(expectedIds);
  }

  // -------------------------------------------------------------------------
  // Test data helpers
  // -------------------------------------------------------------------------

  private UUID sendTestImage() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(TEST_PNG), "test.png", "image/png", TEST_PNG.length);

    messageService.sendFile(new ChatId(chatId), new UserId(firstUserId), command);

    return jdbcTemplate.queryForObject(
        """
        SELECT id
        FROM messages
        WHERE chat_id = ?
        ORDER BY created_at DESC, id DESC
        LIMIT 1
        """,
        UUID.class,
        chatId);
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
        "Test chat",
        Timestamp.from(BASE_TIME));

    return id;
  }

  private void insertChatMember(UUID chatId, UUID userId, String role, UUID lastReadMessageId) {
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
        VALUES (?, ?, ?, ?, ?, ?)
        """,
        UUID.randomUUID(),
        chatId,
        userId,
        role,
        Timestamp.from(BASE_TIME),
        lastReadMessageId);
  }

  private UUID insertMessage(UUID chatId, UUID senderId, Instant createdAt) {
    UUID messageId = UUID.randomUUID();

    String encryptedContent = messageEncryptionPort.encrypt("Integration test message");

    jdbcTemplate.update(
        """
        INSERT INTO messages (
            id,
            chat_id,
            sender_id,
            encrypted_content,
            created_at,
            type,
            file_attachment_id
        )
        VALUES (?, ?, ?, ?, ?, 'TEXT', NULL)
        """,
        messageId,
        chatId,
        senderId,
        encryptedContent,
        Timestamp.from(createdAt));

    return messageId;
  }

  private void updateLastReadMessageId(UUID chatId, UUID userId, UUID messageId) {
    jdbcTemplate.update(
        """
        UPDATE chat_members
        SET last_read_message_id = ?
        WHERE chat_id = ?
          AND user_id = ?
        """,
        messageId,
        chatId,
        userId);
  }

  private UUID findLastReadMessageId(UUID chatId, UUID userId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT last_read_message_id
        FROM chat_members
        WHERE chat_id = ?
          AND user_id = ?
        """,
        UUID.class,
        chatId,
        userId);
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

  private boolean fileAttachmentExists(UUID attachmentId) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            """
            SELECT EXISTS (
                SELECT 1
                FROM file_attachments
                WHERE id = ?
            )
            """,
            Boolean.class,
            attachmentId));
  }

  private int countMessages(UUID chatId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM messages
        WHERE chat_id = ?
        """,
        Integer.class,
        chatId);
  }

  private int countFileAttachmentsByChat(UUID chatId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM messages
        WHERE chat_id = ?
          AND file_attachment_id IS NOT NULL
        """,
        Integer.class,
        chatId);
  }

  private int countOutboxEvents(UUID aggregateId, String eventType) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM outbox_events
        WHERE aggregate_id::text = ?
          AND event_type = ?
        """,
        Integer.class,
        aggregateId.toString(),
        eventType);
  }
}
