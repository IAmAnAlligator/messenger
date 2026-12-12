package com.jeannimi.messenger.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
class ChatControllerIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(ChatControllerIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String CHATS_URL = "/api/chats";

  private static final String PASSWORD = "password123";

  @Autowired private MockMvc mockMvc;

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_chat_controller_it");

    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(ChatControllerIT.class);
  }

  @Test
  void getUserChatsShouldReturnLastMessageWithoutAttachment() throws Exception {
    TestUser sender = registerUser("sender@example.com");
    TestUser recipient = registerUser("recipient@example.com");

    sendPrivateMessage(sender, recipient, "Test message");

    MvcResult result =
        mockMvc
            .perform(get(CHATS_URL).header(HttpHeaders.AUTHORIZATION, bearer(sender.accessToken())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].lastMessage.content").value("Test message"))
            .andExpect(jsonPath("$.content[0].lastMessage.sender.id").value(sender.id().toString()))
            .andExpect(jsonPath("$.content[0].lastMessage.sender.username").value("Test User"))
            .andExpect(jsonPath("$.content[0].lastMessage.attachment").doesNotExist())
            .andReturn();

    String response = result.getResponse().getContentAsString();

    assertThat(com.jayway.jsonpath.JsonPath.<String>read(response, "$.content[0].lastMessage.id"))
        .isNotBlank();

    assertThat(
            com.jayway.jsonpath.JsonPath.<String>read(
                response, "$.content[0].lastMessage.createdAt"))
        .isNotBlank();
  }

  @Test
  void getMemberProfileShouldReturnMemberProfile() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            get(CHATS_URL + "/" + chatId + "/members/" + member1.id() + "/profile")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(member1.id().toString()))
        .andExpect(jsonPath("$.username").value("Test User"))
        .andExpect(jsonPath("$.handle").exists());
  }

  @Test
  void getMemberProfileShouldReturnForbiddenForNonMember() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser outsider = registerUser("outsider@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            get(CHATS_URL + "/" + chatId + "/members/" + member1.id() + "/profile")
                .header(HttpHeaders.AUTHORIZATION, bearer(outsider.accessToken())))
        .andExpect(status().isForbidden());
  }

  @Test
  void getMembersShouldReturnAllChatMembers() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            get(CHATS_URL + "/" + chatId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(3))
        .andExpect(jsonPath("$[?(@.user.id == '%s')].chatRole", admin.id()).value("ADMIN"))
        .andExpect(jsonPath("$[?(@.user.id == '%s')].chatRole", member1.id()).value("MEMBER"))
        .andExpect(jsonPath("$[?(@.user.id == '%s')].chatRole", member2.id()).value("MEMBER"));
  }

  @Test
  void getMembersShouldReturnForbiddenForNonMember() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser outsider = registerUser("outsider@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            get(CHATS_URL + "/" + chatId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(outsider.accessToken())))
        .andExpect(status().isForbidden());
  }

  @Test
  void findPrivateChatShouldReturnExistingPrivateChat() throws Exception {
    TestUser sender = registerUser("sender@example.com");
    TestUser recipient = registerUser("recipient@example.com");

    sendPrivateMessage(sender, recipient, "Hello!");

    MvcResult result =
        mockMvc
            .perform(
                get(CHATS_URL + "/private-with/" + recipient.id())
                    .header(HttpHeaders.AUTHORIZATION, bearer(sender.accessToken())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.type").value("PRIVATE"))
            .andExpect(jsonPath("$.id").exists())
            .andExpect(jsonPath("$.members.length()").value(2))
            .andReturn();

    String chatId = readChatId(result.getResponse().getContentAsString());

    assertThat(getChatType(UUID.fromString(chatId))).isEqualTo("PRIVATE");
    assertThat(getMemberCount(UUID.fromString(chatId))).isEqualTo(2);
  }

  @Test
  void findPrivateChatShouldReturnNotFoundWhenPrivateChatDoesNotExist() throws Exception {
    TestUser sender = registerUser("sender@example.com");
    TestUser recipient = registerUser("recipient@example.com");

    mockMvc
        .perform(
            get(CHATS_URL + "/private-with/" + recipient.id())
                .header(HttpHeaders.AUTHORIZATION, bearer(sender.accessToken())))
        .andExpect(status().isNotFound());
  }

  @Test
  void getUserChatsShouldUseDefaultPageSizeWhenLimitIsNotProvided() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    createGroup(admin, "First Group", member1, member2);
    createGroup(admin, "Second Group", member1, member2);

    mockMvc
        .perform(get(CHATS_URL).header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(2))
        .andExpect(jsonPath("$.hasNext").value(false));
  }

  @Test
  void getUserChatsShouldReturnNextPageWhenCursorIsProvided() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser member3 = registerUser("member3@example.com");
    TestUser member4 = registerUser("member4@example.com");

    UUID firstChatId = createGroup(admin, "First Group", member1, member2);
    UUID secondChatId = createGroup(admin, "Second Group", member3, member4);

    MvcResult firstPageResult =
        mockMvc
            .perform(
                get(CHATS_URL)
                    .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                    .param("limit", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(jsonPath("$.hasNext").value(true))
            .andExpect(jsonPath("$.nextCursor.cursorId").exists())
            .andExpect(jsonPath("$.nextCursor.cursorTime").exists())
            .andReturn();

    String firstPage = firstPageResult.getResponse().getContentAsString();

    String firstPageChatId = com.jayway.jsonpath.JsonPath.read(firstPage, "$.content[0].id");

    String cursorId = com.jayway.jsonpath.JsonPath.read(firstPage, "$.nextCursor.cursorId");

    String cursorTime = com.jayway.jsonpath.JsonPath.read(firstPage, "$.nextCursor.cursorTime");

    assertThat(firstPageChatId).isIn(firstChatId.toString(), secondChatId.toString());

    MvcResult secondPageResult =
        mockMvc
            .perform(
                get(CHATS_URL)
                    .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                    .param("limit", "1")
                    .param("cursorId", cursorId)
                    .param("cursorTime", cursorTime))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(jsonPath("$.hasNext").value(false))
            .andExpect(jsonPath("$.nextCursor").doesNotExist())
            .andReturn();

    String secondPageChatId =
        com.jayway.jsonpath.JsonPath.read(
            secondPageResult.getResponse().getContentAsString(), "$.content[0].id");

    assertThat(secondPageChatId)
        .isIn(firstChatId.toString(), secondChatId.toString())
        .isNotEqualTo(firstPageChatId);
  }

  @Test
  void createGroupChatShouldReturnCreatedAndPersistChatWithMembers() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    MvcResult result =
        mockMvc
            .perform(
                post(CHATS_URL)
                    .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createGroupRequest("Test Group", member1.id(), member2.id())))
            .andExpect(status().isCreated())
            .andReturn();

    UUID chatId = extractChatId(result);

    assertThat(existsChat(chatId)).isTrue();
    assertThat(getChatType(chatId)).isEqualTo("GROUP");
    assertThat(getChatName(chatId)).isEqualTo("Test Group");

    assertThat(getMemberCount(chatId)).isEqualTo(3);
    assertThat(getMemberRole(chatId, admin.id())).isEqualTo("ADMIN");
    assertThat(getMemberRole(chatId, member1.id())).isEqualTo("MEMBER");
    assertThat(getMemberRole(chatId, member2.id())).isEqualTo("MEMBER");
  }

  @Test
  void getUserChatsShouldReturnOnlyChatsOfCurrentUser() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser outsider = registerUser("outsider@example.com");

    UUID firstChatId = createGroup(admin, "First Group", member1, member2);

    TestUser secondMember1 = registerUser("member3@example.com");
    TestUser secondMember2 = registerUser("member4@example.com");

    UUID secondChatId = createGroup(admin, "Second Group", secondMember1, secondMember2);

    TestUser outsiderMember1 = registerUser("member5@example.com");
    TestUser outsiderMember2 = registerUser("member6@example.com");

    createGroup(outsider, "Outsider Group", outsiderMember1, outsiderMember2);

    MvcResult result =
        mockMvc
            .perform(get(CHATS_URL).header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
            .andExpect(status().isOk())
            .andReturn();

    String response = result.getResponse().getContentAsString();

    assertThat(readChatIds(response))
        .contains(firstChatId.toString(), secondChatId.toString())
        .doesNotContain(outsider.id().toString());

    assertThat(readChatIds(response)).hasSize(2);
  }

  @Test
  void getChatShouldReturnChatWhenUserIsMember() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    MvcResult result =
        mockMvc
            .perform(
                get(CHATS_URL + "/" + chatId)
                    .header(HttpHeaders.AUTHORIZATION, bearer(member1.accessToken())))
            .andExpect(status().isOk())
            .andReturn();

    assertThat(readChatId(result.getResponse().getContentAsString())).isEqualTo(chatId.toString());
  }

  @Test
  void renameGroupChatShouldReturnNoContentAndPersistNewName() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Old Name", member1, member2);

    mockMvc
        .perform(
            patch(CHATS_URL + "/" + chatId + "/name")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameChatRequest("New Name")))
        .andExpect(status().isNoContent());

    assertThat(getChatName(chatId)).isEqualTo("New Name");
  }

  @Test
  void addMemberShouldReturnNoContentAndPersistNewMember() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser newMember = registerUser("newmember@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            post(CHATS_URL + "/" + chatId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                .param("userId", newMember.id().toString()))
        .andExpect(status().isNoContent());

    assertThat(getMemberCount(chatId)).isEqualTo(4);
    assertThat(getMemberRole(chatId, newMember.id())).isEqualTo("MEMBER");
  }

  @Test
  void removeMemberShouldReturnNoContentAndDeleteMembership() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            delete(CHATS_URL + "/" + chatId + "/members/" + member2.id())
                .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
        .andExpect(status().isNoContent());

    assertThat(isMember(chatId, member2.id())).isFalse();
    assertThat(getMemberCount(chatId)).isEqualTo(2);
  }

  @Test
  void leaveChatShouldReturnNoContentAndDeleteMembership() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            delete(CHATS_URL + "/" + chatId + "/leave")
                .header(HttpHeaders.AUTHORIZATION, bearer(member1.accessToken())))
        .andExpect(status().isNoContent());

    assertThat(isMember(chatId, member1.id())).isFalse();
    assertThat(getMemberCount(chatId)).isEqualTo(2);
  }

  @Test
  void deleteChatShouldReturnNoContentAndDeleteChat() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            delete(CHATS_URL + "/" + chatId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
        .andExpect(status().isNoContent());

    assertThat(existsChat(chatId)).isFalse();
    assertThat(getMemberCount(chatId)).isZero();
  }

  @Test
  void modifyChatShouldReturnUnauthorizedWithoutAccessToken() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            patch(CHATS_URL + "/" + chatId + "/name")
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameChatRequest("New Name")))
        .andExpect(status().isUnauthorized());

    assertThat(getChatName(chatId)).isEqualTo("Test Group");
  }

  @Test
  void modifyForeignChatShouldReturnForbidden() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    TestUser outsider = registerUser("outsider@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            patch(CHATS_URL + "/" + chatId + "/name")
                .header(HttpHeaders.AUTHORIZATION, bearer(outsider.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameChatRequest("Hacked Name")))
        .andExpect(status().isForbidden());

    assertThat(getChatName(chatId)).isEqualTo("Test Group");
  }

  @Test
  void memberShouldNotBeAllowedToRenameGroup() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            patch(CHATS_URL + "/" + chatId + "/name")
                .header(HttpHeaders.AUTHORIZATION, bearer(member1.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameChatRequest("New Name")))
        .andExpect(status().isForbidden());

    assertThat(getChatName(chatId)).isEqualTo("Test Group");
  }

  @Test
  void memberShouldNotBeAllowedToAddOrRemoveMembers() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser newMember = registerUser("newmember@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            post(CHATS_URL + "/" + chatId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(member1.accessToken()))
                .param("userId", newMember.id().toString()))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            delete(CHATS_URL + "/" + chatId + "/members/" + member2.id())
                .header(HttpHeaders.AUTHORIZATION, bearer(member1.accessToken())))
        .andExpect(status().isForbidden());

    assertThat(getMemberCount(chatId)).isEqualTo(3);
    assertThat(isMember(chatId, newMember.id())).isFalse();
    assertThat(isMember(chatId, member2.id())).isTrue();
  }

  @Test
  void memberShouldNotBeAllowedToDeleteGroup() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            delete(CHATS_URL + "/" + chatId)
                .header(HttpHeaders.AUTHORIZATION, bearer(member1.accessToken())))
        .andExpect(status().isForbidden());

    assertThat(existsChat(chatId)).isTrue();
  }

  @Test
  void createGroupChatShouldAlwaysCreateGroupAndNotPrivateChat() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    MvcResult result =
        mockMvc
            .perform(
                post(CHATS_URL)
                    .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createGroupRequest("Test Group", member1.id(), member2.id())))
            .andExpect(status().isCreated())
            .andReturn();

    UUID chatId = extractChatId(result);

    assertThat(getChatType(chatId)).isEqualTo("GROUP");
    assertThat(getMemberCount(chatId)).isEqualTo(3);
  }

  @Test
  void adminShouldNotBeAllowedToLeaveGroup() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, "Test Group", member1, member2);

    mockMvc
        .perform(
            delete(CHATS_URL + "/" + chatId + "/leave")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
        .andExpect(status().isForbidden());

    assertThat(isMember(chatId, admin.id())).isTrue();
    assertThat(getMemberRole(chatId, admin.id())).isEqualTo("ADMIN");
  }

  private TestUser registerUser(String email) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(REGISTER_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(registerRequest(email)))
            .andExpect(status().isCreated())
            .andReturn();

    String accessToken =
        com.jayway.jsonpath.JsonPath.read(
            result.getResponse().getContentAsString(), "$.accessToken");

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
                    .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createGroupRequest(name, member1.id(), member2.id())))
            .andExpect(status().isCreated())
            .andReturn();

    return extractChatId(result);
  }

  private String registerRequest(String email) {
    return """
        {
          "username": "Test User",
          "email": "%s",
          "password": "%s"
        }
        """
        .formatted(email, PASSWORD);
  }

  private String createGroupRequest(String name, UUID member1, UUID member2) {
    return """
        {
          "name": "%s",
          "memberIds": ["%s", "%s"]
        }
        """
        .formatted(name, member1, member2);
  }

  private String renameChatRequest(String name) {
    return """
        {
          "name": "%s"
        }
        """.formatted(name);
  }

  private String bearer(String accessToken) {
    return "Bearer " + accessToken;
  }

  private UUID extractChatId(MvcResult result) throws Exception {
    return UUID.fromString(
        com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
  }

  private String readChatId(String response) {
    return com.jayway.jsonpath.JsonPath.read(response, "$.id");
  }

  private java.util.List<String> readChatIds(String response) {
    return com.jayway.jsonpath.JsonPath.read(response, "$.content[*].id");
  }

  private boolean existsChat(UUID chatId) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM chats WHERE id = ?)", Boolean.class, chatId));
  }

  private String getChatType(UUID chatId) {
    return jdbcTemplate.queryForObject("SELECT type FROM chats WHERE id = ?", String.class, chatId);
  }

  private String getChatName(UUID chatId) {
    return jdbcTemplate.queryForObject("SELECT name FROM chats WHERE id = ?", String.class, chatId);
  }

  private int getMemberCount(UUID chatId) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM chat_members WHERE chat_id = ?", Integer.class, chatId);
  }

  private String getMemberRole(UUID chatId, UUID userId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT role
        FROM chat_members
        WHERE chat_id = ?
          AND user_id = ?
        """,
        String.class,
        chatId,
        userId);
  }

  private boolean isMember(UUID chatId, UUID userId) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            """
            SELECT EXISTS(
                SELECT 1
                FROM chat_members
                WHERE chat_id = ?
                  AND user_id = ?
            )
            """,
            Boolean.class,
            chatId,
            userId));
  }

  private void sendPrivateMessage(TestUser sender, TestUser recipient, String content)
      throws Exception {

    mockMvc
        .perform(
            post("/api/private-messages/" + recipient.id())
                .header(HttpHeaders.AUTHORIZATION, bearer(sender.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                  {
                    "content": "%s"
                  }
                  """
                        .formatted(content)))
        .andExpect(status().isCreated());
  }

  private record TestUser(UUID id, String accessToken) {}
}
