package com.jeannimi.messenger.adapter.in.web.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.util.MimeTypeUtils.TEXT_PLAIN_VALUE;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
class PrivateMessageControllerIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY =
      TestStorage.createFor(PrivateMessageControllerIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String PRIVATE_MESSAGES_URL = "/api/private-messages";
  private static final String PASSWORD = "password123";

  @Autowired private MockMvc mockMvc;

  @Autowired private ObjectMapper objectMapper;

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_private_message_controller_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(PrivateMessageControllerIT.class);
  }

  @Test
  void shouldSendMessageAndCreatePrivateChat() throws Exception {
    TestUser sender = registerUser("sender@example.com");
    TestUser recipient = registerUser("recipient@example.com");

    String content = "Hello!";

    MvcResult result =
        mockMvc
            .perform(
                post(privateMessagesUrl(recipient.id()))
                    .header("Authorization", bearer(sender.accessToken()))
                    .contentType(APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new MessageRequest(content))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andExpect(jsonPath("$.chatId").isNotEmpty())
            .andExpect(jsonPath("$.content").value(content))
            .andReturn();

    UUID messageId =
        UUID.fromString(
            objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());

    UUID chatId =
        UUID.fromString(
            objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("chatId")
                .asText());

    assertThat(messageExists(messageId)).isTrue();
    assertThat(countMessages(chatId)).isEqualTo(1);
    assertThat(countChatMembers(chatId)).isEqualTo(2);
    assertThat(getChatType(chatId)).isEqualTo("PRIVATE");
    assertThat(getPrivateKey(chatId)).isNotBlank();
  }

  @Test
  void shouldReuseExistingPrivateChat() throws Exception {
    TestUser sender = registerUser("sender@example.com");
    TestUser recipient = registerUser("recipient@example.com");

    UUID firstChatId = sendMessage(sender, recipient.id(), "First message");

    UUID secondChatId = sendMessage(sender, recipient.id(), "Second message");

    assertThat(secondChatId).isEqualTo(firstChatId);
    assertThat(countMessages(firstChatId)).isEqualTo(2);
    assertThat(countChats()).isEqualTo(1);
    assertThat(countChatMembers(firstChatId)).isEqualTo(2);
  }

  @Test
  void shouldRejectBlankMessage() throws Exception {
    TestUser sender = registerUser("sender@example.com");
    TestUser recipient = registerUser("recipient@example.com");

    mockMvc
        .perform(
            post(privateMessagesUrl(recipient.id()))
                .header("Authorization", bearer(sender.accessToken()))
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new MessageRequest("   "))))
        .andExpect(status().isBadRequest());

    assertThat(countChats()).isZero();
    assertThat(countMessages()).isZero();
  }

  @Test
  void shouldRejectSendingMessageWithoutAuthentication() throws Exception {
    TestUser recipient = registerUser("recipient@example.com");

    mockMvc
        .perform(
            post(privateMessagesUrl(recipient.id()))
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new MessageRequest("Hello!"))))
        .andExpect(status().isUnauthorized());

    assertThat(countChats()).isZero();
    assertThat(countMessages()).isZero();
  }

  @Test
  void shouldSendFileAndCreatePrivateChat() throws Exception {
    TestUser sender = registerUser("sender@example.com");
    TestUser recipient = registerUser("recipient@example.com");

    byte[] content = "Hello from file".getBytes(StandardCharsets.UTF_8);

    MockMultipartFile file =
        new MockMultipartFile("file", "message.txt", TEXT_PLAIN_VALUE, content);

    MvcResult result =
        mockMvc
            .perform(
                multipart(privateMessagesUrl(recipient.id()) + "/file")
                    .file(file)
                    .header("Authorization", bearer(sender.accessToken())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andExpect(jsonPath("$.chatId").isNotEmpty())
            .andExpect(jsonPath("$.attachment").isNotEmpty())
            .andExpect(jsonPath("$.attachment.contentType").value(TEXT_PLAIN_VALUE))
            .andExpect(jsonPath("$.attachment.id").isNotEmpty())
            .andExpect(jsonPath("$.attachment.originalFileName").value("message.txt"))
            .andExpect(jsonPath("$.attachment.size").value(content.length))
            .andExpect(
                jsonPath("$.attachment.url").value(org.hamcrest.Matchers.startsWith("/api/chats/")))
            .andReturn();

    var response = objectMapper.readTree(result.getResponse().getContentAsString());

    UUID messageId = UUID.fromString(response.get("id").asText());
    UUID chatId = UUID.fromString(response.get("chatId").asText());

    assertThat(messageExists(messageId)).isTrue();
    assertThat(countMessages(chatId)).isEqualTo(1);
    assertThat(countChatMembers(chatId)).isEqualTo(2);
    assertThat(getChatType(chatId)).isEqualTo("PRIVATE");
  }

  @Test
  void shouldRejectSendingFileWithoutAuthentication() throws Exception {
    TestUser recipient = registerUser("recipient@example.com");

    MockMultipartFile file =
        new MockMultipartFile(
            "file", "message.txt", TEXT_PLAIN_VALUE, "Hello".getBytes(StandardCharsets.UTF_8));

    mockMvc
        .perform(multipart(privateMessagesUrl(recipient.id()) + "/file").file(file))
        .andExpect(status().isUnauthorized());

    assertThat(countChats()).isZero();
    assertThat(countMessages()).isZero();
  }

  private UUID sendMessage(TestUser sender, UUID recipientId, String content) throws Exception {

    MvcResult result =
        mockMvc
            .perform(
                post(privateMessagesUrl(recipientId))
                    .header("Authorization", bearer(sender.accessToken()))
                    .contentType(APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new MessageRequest(content))))
            .andExpect(status().isCreated())
            .andReturn();

    return UUID.fromString(
        objectMapper.readTree(result.getResponse().getContentAsString()).get("chatId").asText());
  }

  private TestUser registerUser(String email) throws Exception {
    String request =
        objectMapper.writeValueAsString(new RegisterRequest("Test User", email, PASSWORD));

    MvcResult result =
        mockMvc
            .perform(post(REGISTER_URL).contentType(APPLICATION_JSON).content(request))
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

  private String privateMessagesUrl(UUID recipientId) {
    return PRIVATE_MESSAGES_URL + "/" + recipientId;
  }

  private String bearer(String token) {
    return "Bearer " + token;
  }

  private boolean messageExists(UUID messageId) {
    Boolean exists =
        jdbcTemplate.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM messages WHERE id = ?)", Boolean.class, messageId);

    return Boolean.TRUE.equals(exists);
  }

  private int countMessages(UUID chatId) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM messages WHERE chat_id = ?", Integer.class, chatId);
  }

  private int countMessages() {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages", Integer.class);
  }

  private int countChats() {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM chats", Integer.class);
  }

  private int countChatMembers(UUID chatId) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM chat_members WHERE chat_id = ?", Integer.class, chatId);
  }

  private String getChatType(UUID chatId) {
    return jdbcTemplate.queryForObject("SELECT type FROM chats WHERE id = ?", String.class, chatId);
  }

  private String getPrivateKey(UUID chatId) {
    return jdbcTemplate.queryForObject(
        "SELECT private_key FROM chats WHERE id = ?", String.class, chatId);
  }

  private record TestUser(UUID id, String accessToken) {}

  private record MessageRequest(String content) {}

  private record RegisterRequest(String username, String email, String password) {}
}
