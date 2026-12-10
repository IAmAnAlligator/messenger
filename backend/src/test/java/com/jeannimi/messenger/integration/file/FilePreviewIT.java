package com.jeannimi.messenger.integration.file;

import static org.assertj.core.api.Assertions.assertThat;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.application.common.pagination.CursorPageQuery;
import com.jeannimi.messenger.application.message.command.FileUploadCommand;
import com.jeannimi.messenger.application.message.dto.FileDownloadResult;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import com.jeannimi.messenger.application.message.service.MessageServiceImpl;
import com.jeannimi.messenger.application.port.out.security.MessageEncryptionPort;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.TestStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.imageio.ImageIO;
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
class FilePreviewIT extends AbstractPostgresIntegrationTest {

  private static final Instant BASE_TIME = Instant.parse("2026-01-01T10:00:00Z");

  private static final String TEST_KEY = Base64.getEncoder().encodeToString(new byte[32]);

  private static final int ORIGINAL_WIDTH = 800;
  private static final int ORIGINAL_HEIGHT = 600;

  private static final int THUMBNAIL_WIDTH = 320;
  private static final int THUMBNAIL_HEIGHT = 240;

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(FilePreviewIT.class);

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {

    registerDatabase(registry, "messenger_file_preview_it");

    registry.add("encryption.messages.active-key-id", () -> 1);
    registry.add("encryption.messages.keys.1", () -> TEST_KEY);

    registry.add("encryption.files.active-key-id", () -> 1);
    registry.add("encryption.files.keys.1", () -> TEST_KEY);

    registry.add("file.storage.location", STORAGE_DIRECTORY::toString);
  }

  @Autowired private MessageServiceImpl messageService;

  @Autowired private MessageEncryptionPort messageEncryptionPort;

  private UUID chatId;
  private UUID firstUserId;
  private UUID secondUserId;

  private byte[] originalImage;

  @BeforeEach
  void setUp() throws IOException {

    cleanDatabase();

    firstUserId = insertUser();
    secondUserId = insertUser();

    chatId = insertChat();

    insertChatMember(chatId, firstUserId, "ADMIN");
    insertChatMember(chatId, secondUserId, "MEMBER");

    originalImage = createImage(ORIGINAL_WIDTH, ORIGINAL_HEIGHT);
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(FilePreviewIT.class);
  }

  // -------------------------------------------------------------------------
  // Thumbnail generation and storage
  // -------------------------------------------------------------------------

  @Test
  void shouldStoreThumbnailSeparatelyFromOriginal() throws IOException {

    // Arrange
    UUID messageId = sendTestImage();

    AttachmentMetadata attachment = findAttachment(messageId);

    // Act
    Path originalPath = STORAGE_DIRECTORY.resolve(attachment.storageFileName());

    Path thumbnailPath = STORAGE_DIRECTORY.resolve(attachment.storageFileName() + ".thumbnail.jpg");

    // Assert
    assertThat(Files.exists(originalPath)).isTrue();
    assertThat(Files.exists(thumbnailPath)).isTrue();

    assertThat(Files.readAllBytes(originalPath)).isNotEqualTo(Files.readAllBytes(thumbnailPath));

    assertThat(attachment.thumbnailContentType()).isEqualTo("image/jpeg");

    assertThat(attachment.contentType()).isEqualTo("image/png");
  }

  @Test
  void shouldStoreThumbnailWithReducedDimensions() throws IOException {

    // Arrange
    UUID messageId = sendTestImage();

    AttachmentMetadata attachment = findAttachment(messageId);

    Path thumbnailPath = STORAGE_DIRECTORY.resolve(attachment.storageFileName() + ".thumbnail.jpg");

    // Act
    FileDownloadResult result =
        messageService.getThumbnail(
            new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId));

    byte[] thumbnailContent;

    try (var inputStream = result.inputStream()) {
      thumbnailContent = inputStream.readAllBytes();
    }

    BufferedImage thumbnail = ImageIO.read(new ByteArrayInputStream(thumbnailContent));

    // Assert
    assertThat(Files.exists(thumbnailPath)).isTrue();

    assertThat(thumbnail).isNotNull();

    assertThat(thumbnail.getWidth()).isEqualTo(THUMBNAIL_WIDTH);

    assertThat(thumbnail.getHeight()).isEqualTo(THUMBNAIL_HEIGHT);

    assertThat(result.contentType()).isEqualTo("image/jpeg");
  }

  // -------------------------------------------------------------------------
  // Original image preservation
  // -------------------------------------------------------------------------

  @Test
  void shouldPreserveOriginalImageAfterThumbnailGeneration() throws IOException {

    // Arrange
    UUID messageId = sendTestImage();

    AttachmentMetadata attachment = findAttachment(messageId);

    Path originalPath = STORAGE_DIRECTORY.resolve(attachment.storageFileName());

    byte[] encryptedOriginal = Files.readAllBytes(originalPath);

    // Act
    FileDownloadResult result =
        messageService.getFile(
            new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId));

    byte[] downloadedOriginal;

    try (var inputStream = result.inputStream()) {
      downloadedOriginal = inputStream.readAllBytes();
    }

    // Assert
    assertThat(Files.exists(originalPath)).isTrue();

    assertThat(encryptedOriginal).isNotEqualTo(originalImage);

    assertThat(downloadedOriginal).containsExactly(originalImage);

    assertThat(result.fileName()).isEqualTo("test.png");

    assertThat(result.contentType()).isEqualTo("image/png");
  }

  // -------------------------------------------------------------------------
  // Message list and preview
  // -------------------------------------------------------------------------

  @Test
  void shouldReturnPreviewForImageInMessageList() throws IOException {
    // Arrange
    UUID messageId = sendTestImage();

    // Act
    var result =
        messageService.getMessages(
            new ChatId(chatId),
            new UserId(secondUserId),
            new CursorPageQuery<MessageId>(null, null, 10));

    // Assert: image message is present in the list with attachment metadata
    MessageResult message =
        result.content().stream()
            .filter(item -> item.id().equals(new MessageId(messageId)))
            .findFirst()
            .orElseThrow();

    assertThat(message.attachment()).isNotNull();
    assertThat(message.attachment().originalFileName()).isEqualTo("test.png");
    assertThat(message.attachment().contentType()).isEqualTo("image/png");
    assertThat(message.attachment().size()).isPositive();

    // Request the preview for the image message
    FileDownloadResult preview =
        messageService.getThumbnail(
            new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId));

    assertThat(preview).isNotNull();
    assertThat(preview.contentType()).isEqualTo("image/jpeg");

    try (var inputStream = preview.inputStream()) {
      BufferedImage image = ImageIO.read(inputStream);

      assertThat(image).isNotNull();
      assertThat(image.getWidth()).isEqualTo(THUMBNAIL_WIDTH);
      assertThat(image.getHeight()).isEqualTo(THUMBNAIL_HEIGHT);
    }
  }

  // -------------------------------------------------------------------------
  // Original image download
  // -------------------------------------------------------------------------

  @Test
  void shouldReturnOriginalImageWhenOpeningImage() throws IOException {

    // Arrange
    UUID messageId = sendTestImage();

    // Act
    FileDownloadResult result =
        messageService.getFile(
            new ChatId(chatId), new MessageId(messageId), new UserId(secondUserId));

    // Assert
    assertThat(result).isNotNull();

    assertThat(result.fileName()).isEqualTo("test.png");

    assertThat(result.contentType()).isEqualTo("image/png");

    try (var inputStream = result.inputStream()) {

      byte[] content = inputStream.readAllBytes();

      assertThat(content).containsExactly(originalImage);

      BufferedImage image = ImageIO.read(new ByteArrayInputStream(content));

      assertThat(image).isNotNull();

      assertThat(image.getWidth()).isEqualTo(ORIGINAL_WIDTH);

      assertThat(image.getHeight()).isEqualTo(ORIGINAL_HEIGHT);
    }
  }

  // -------------------------------------------------------------------------
  // Test data helpers
  // -------------------------------------------------------------------------

  private UUID sendTestImage() {

    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(originalImage), "test.png", "image/png", originalImage.length);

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

  private AttachmentMetadata findAttachment(UUID messageId) {

    return jdbcTemplate.queryForObject(
        """
        SELECT fa.storage_file_name,
               fa.content_type,
               fa.thumbnail_content_type
        FROM file_attachments fa
        JOIN messages m ON m.file_attachment_id = fa.id
        WHERE m.id = ?
        """,
        (rs, rowNum) ->
            new AttachmentMetadata(
                rs.getString("storage_file_name"),
                rs.getString("content_type"),
                rs.getString("thumbnail_content_type")),
        messageId);
  }

  private byte[] createImage(int width, int height) throws IOException {

    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

    // Fill the image with non-uniform content.
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        int red = x % 256;
        int green = y % 256;
        int blue = (x + y) % 256;

        image.setRGB(x, y, (red << 16) | (green << 8) | blue);
      }
    }

    ByteArrayOutputStream output = new ByteArrayOutputStream();

    boolean written = ImageIO.write(image, "png", output);

    if (!written) {
      throw new IllegalStateException("PNG writer is unavailable");
    }

    return output.toByteArray();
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
        "File preview test chat",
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

  private record AttachmentMetadata(
      String storageFileName, String contentType, String thumbnailContentType) {}
}
