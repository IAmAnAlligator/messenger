package com.jeannimi.messenger.adapter.in.web.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.in.web.message.dto.MessageSendRequest;
import com.jeannimi.messenger.support.TestStorage;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=false",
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
      "encryption.messages.active-key-id=1",
      "encryption.messages.keys.1=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "encryption.files.active-key-id=1",
      "encryption.files.keys.1=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "app.web-push.enabled=false",
      "app.notification.outbox.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@AutoConfigureMockMvc
// @DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class MessageControllerIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(MessageControllerIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String CHATS_URL = "/api/chats";
  private static final String PASSWORD = "password123";

  @Autowired private MockMvc mockMvc;

  @Autowired private ObjectMapper objectMapper;

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_message_controller_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(MessageControllerIT.class);
  }

  @Test
  void shouldSendMessage() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    String content = "Hello, world!";

    MvcResult result =
        mockMvc
            .perform(
                post(messagesUrl(chatId))
                    .header("Authorization", bearer(admin.accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new MessageSendRequest(content))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andExpect(jsonPath("$.chatId").value(chatId.toString()))
            .andExpect(jsonPath("$.content").value(content))
            .andExpect(jsonPath("$.sender").isNotEmpty())
            .andReturn();

    UUID messageId =
        UUID.fromString(
            objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());

    assertThat(messageExists(messageId)).isTrue();
    assertLastMessageAtMatchesMessage(chatId, messageId);
  }

  @Test
  void shouldRejectMessageWithBlankContent() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    mockMvc
        .perform(
            post(messagesUrl(chatId))
                .header("Authorization", bearer(admin.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"content": "   "}
                    """))
        .andExpect(status().isBadRequest());

    assertThat(countMessages(chatId)).isZero();
  }

  @Test
  void shouldRejectSendingMessageByNonMember() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser outsider = registerUser("outsider@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    mockMvc
        .perform(
            post(messagesUrl(chatId))
                .header("Authorization", bearer(outsider.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"content": "Hello!"}
                    """))
        .andExpect(status().isForbidden());

    assertThat(countMessages(chatId)).isZero();
  }

  @Test
  void shouldGetMessages() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    UUID firstMessageId = sendMessage(admin, chatId, "First message");
    UUID secondMessageId = sendMessage(member1, chatId, "Second message");

    MvcResult result =
        mockMvc
            .perform(get(messagesUrl(chatId)).header("Authorization", bearer(admin.accessToken())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isArray())
            .andExpect(jsonPath("$.content.length()").value(2))
            .andExpect(jsonPath("$.hasNext").value(false))
            .andReturn();

    JsonNode content =
        objectMapper.readTree(result.getResponse().getContentAsString()).get("content");

    assertThat(content.findValuesAsText("id"))
        .contains(firstMessageId.toString(), secondMessageId.toString());
  }

  @Test
  void shouldGetNextPageOfMessages() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    sendMessage(admin, chatId, "First message");
    sendMessage(member1, chatId, "Second message");
    sendMessage(member2, chatId, "Third message");

    MvcResult firstPageResult =
        mockMvc
            .perform(
                get(messagesUrl(chatId))
                    .param("limit", "2")
                    .header("Authorization", bearer(admin.accessToken())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(2))
            .andExpect(jsonPath("$.hasNext").value(true))
            .andExpect(jsonPath("$.nextCursor.cursorId").isNotEmpty())
            .andExpect(jsonPath("$.nextCursor.cursorTime").isNotEmpty())
            .andReturn();

    JsonNode firstPage = objectMapper.readTree(firstPageResult.getResponse().getContentAsString());

    String cursorId = firstPage.get("nextCursor").get("cursorId").asText();
    String cursorTime = firstPage.get("nextCursor").get("cursorTime").asText();

    MvcResult secondPageResult =
        mockMvc
            .perform(
                get(messagesUrl(chatId))
                    .param("limit", "2")
                    .param("cursorId", cursorId)
                    .param("cursorTime", cursorTime)
                    .header("Authorization", bearer(admin.accessToken())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(jsonPath("$.hasNext").value(false))
            .andExpect(jsonPath("$.nextCursor").doesNotExist())
            .andReturn();

    JsonNode secondPage =
        objectMapper.readTree(secondPageResult.getResponse().getContentAsString());

    assertThat(firstPage.get("content").findValuesAsText("id"))
        .doesNotContain(secondPage.get("content").get(0).get("id").asText());
  }

  @Test
  void shouldRejectGettingMessagesByNonMember() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser outsider = registerUser("outsider@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    mockMvc
        .perform(get(messagesUrl(chatId)).header("Authorization", bearer(outsider.accessToken())))
        .andExpect(status().isForbidden());
  }

  @Test
  void shouldGetMessageById() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);
    UUID messageId = sendMessage(admin, chatId, "Test message");

    mockMvc
        .perform(
            get(messageUrl(chatId, messageId))
                .header("Authorization", bearer(member1.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(messageId.toString()))
        .andExpect(jsonPath("$.chatId").value(chatId.toString()))
        .andExpect(jsonPath("$.content").value("Test message"));
  }

  @Test
  void shouldNotGetMessageFromAnotherChat() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID firstChatId = createGroup(admin, "First chat", member1, member2);
    UUID secondChatId = createGroup(admin, "Second chat", member1, member2);

    UUID messageId = sendMessage(admin, firstChatId, "Test message");

    mockMvc
        .perform(
            get(messageUrl(secondChatId, messageId))
                .header("Authorization", bearer(admin.accessToken())))
        .andExpect(status().isNotFound());
  }

  @Test
  void shouldDeleteOwnMessage() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);
    UUID messageId = sendMessage(admin, chatId, "Message to delete");

    mockMvc
        .perform(
            delete(messageUrl(chatId, messageId))
                .header("Authorization", bearer(admin.accessToken())))
        .andExpect(status().isNoContent());

    assertThat(messageExists(messageId)).isFalse();
  }

  @Test
  void shouldRejectDeletingMessageOfAnotherUser() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);
    UUID messageId = sendMessage(member1, chatId, "Member message");

    mockMvc
        .perform(
            delete(messageUrl(chatId, messageId))
                .header("Authorization", bearer(admin.accessToken())))
        .andExpect(status().isForbidden());

    assertThat(messageExists(messageId)).isTrue();
  }

  @Test
  void shouldSendFile() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    byte[] fileContent = "Test file content".getBytes(StandardCharsets.UTF_8);

    MockMultipartFile file =
        new MockMultipartFile("file", "test.txt", MediaType.TEXT_PLAIN_VALUE, fileContent);

    MvcResult result =
        mockMvc
            .perform(
                multipart(messagesUrl(chatId) + "/file")
                    .file(file)
                    .header("Authorization", bearer(admin.accessToken())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andExpect(jsonPath("$.chatId").value(chatId.toString()))
            .andExpect(jsonPath("$.attachment").isNotEmpty())
            .andReturn();

    UUID messageId =
        UUID.fromString(
            objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());

    assertThat(messageExists(messageId)).isTrue();
    assertLastMessageAtMatchesMessage(chatId, messageId);

    Integer attachmentCount =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM messages m
            WHERE m.id = ?
              AND m.file_attachment_id IS NOT NULL
            """,
            Integer.class,
            messageId);

    assertThat(attachmentCount).isEqualTo(1);
  }

  @Test
  void shouldGetFile() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    byte[] originalContent = "File content for download".getBytes(StandardCharsets.UTF_8);

    UUID messageId =
        sendFile(admin, chatId, "document.txt", MediaType.TEXT_PLAIN_VALUE, originalContent);

    MvcResult result =
        mockMvc
            .perform(
                get(messageUrl(chatId, messageId) + "/file")
                    .header("Authorization", bearer(member1.accessToken())))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
            .andReturn();

    assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(originalContent);
  }

  @Test
  void shouldGetThumbnail() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test chat", member1, member2);

    byte[] imageContent = createPngImage(640, 480);

    UUID messageId = sendFile(admin, chatId, "image.png", MediaType.IMAGE_PNG_VALUE, imageContent);

    MvcResult result =
        mockMvc
            .perform(
                get(messageUrl(chatId, messageId) + "/file/thumbnail")
                    .header("Authorization", bearer(member1.accessToken())))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_JPEG))
            .andReturn();

    byte[] thumbnailContent = result.getResponse().getContentAsByteArray();

    BufferedImage thumbnail = ImageIO.read(new ByteArrayInputStream(thumbnailContent));

    assertThat(thumbnail).isNotNull();
    assertThat(thumbnail.getWidth()).isLessThanOrEqualTo(320);
    assertThat(thumbnail.getHeight()).isLessThanOrEqualTo(320);
    assertThat(thumbnail.getWidth()).isPositive();
    assertThat(thumbnail.getHeight()).isPositive();
  }

  private UUID sendFile(
      TestUser sender, UUID chatId, String filename, String contentType, byte[] content)
      throws Exception {

    MockMultipartFile file = new MockMultipartFile("file", filename, contentType, content);

    MvcResult result =
        mockMvc
            .perform(
                multipart(messagesUrl(chatId) + "/file")
                    .file(file)
                    .header("Authorization", bearer(sender.accessToken())))
            .andExpect(status().isCreated())
            .andReturn();

    return UUID.fromString(
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }

  private byte[] createPngImage(int width, int height) throws IOException {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

    Graphics2D graphics = image.createGraphics();

    try {
      graphics.setColor(Color.WHITE);
      graphics.fillRect(0, 0, width, height);

      graphics.setColor(Color.BLUE);
      graphics.fillRect(100, 100, 200, 200);
    } finally {
      graphics.dispose();
    }

    ByteArrayOutputStream output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);

    return output.toByteArray();
  }

  private UUID sendMessage(TestUser sender, UUID chatId, String content) throws Exception {

    MvcResult result =
        mockMvc
            .perform(
                post(messagesUrl(chatId))
                    .header("Authorization", bearer(sender.accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new MessageSendRequest(content))))
            .andExpect(status().isCreated())
            .andReturn();

    return UUID.fromString(
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }

  private TestUser registerUser(String email) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(REGISTER_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "username": "Test User",
                          "email": "%s",
                          "password": "%s"
                        }
                        """
                            .formatted(email, PASSWORD)))
            .andExpect(status().isCreated())
            .andReturn();

    String accessToken =
        objectMapper
            .readTree(result.getResponse().getContentAsString())
            .get("accessToken")
            .asText();

    UUID userId =
        jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);

    return new TestUser(userId, accessToken);
  }

  private UUID createGroup(TestUser admin, String name, TestUser member1, TestUser member2)
      throws Exception {

    MvcResult result =
        mockMvc
            .perform(
                post(CHATS_URL)
                    .header("Authorization", bearer(admin.accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "name": "%s",
                          "memberIds": ["%s", "%s"]
                        }
                        """
                            .formatted(name, member1.id(), member2.id())))
            .andExpect(status().isCreated())
            .andReturn();

    return UUID.fromString(
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }

  private String messagesUrl(UUID chatId) {
    return CHATS_URL + "/" + chatId + "/messages";
  }

  private String messageUrl(UUID chatId, UUID messageId) {
    return messagesUrl(chatId) + "/" + messageId;
  }

  private String bearer(String accessToken) {
    return "Bearer " + accessToken;
  }

  private boolean messageExists(UUID messageId) {
    Integer count =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM messages WHERE id = ?", Integer.class, messageId);

    return count != null && count > 0;
  }

  private int countMessages(UUID chatId) {
    Integer count =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM messages WHERE chat_id = ?", Integer.class, chatId);

    return count == null ? 0 : count;
  }

  private void assertLastMessageAtMatchesMessage(UUID chatId, UUID messageId) {
    Instant messageCreatedAt =
        jdbcTemplate.queryForObject(
            "SELECT created_at FROM messages WHERE id = ?", Instant.class, messageId);

    Instant lastMessageAt =
        jdbcTemplate.queryForObject(
            "SELECT last_message_at FROM chats WHERE id = ?", Instant.class, chatId);

    assertThat(lastMessageAt).isEqualTo(messageCreatedAt);
  }

  private record TestUser(UUID id, String accessToken) {}
}
