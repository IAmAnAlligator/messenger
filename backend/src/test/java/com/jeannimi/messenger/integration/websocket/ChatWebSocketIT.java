package com.jeannimi.messenger.integration.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.in.security.websocket.WsUserPrincipal;
import com.jeannimi.messenger.adapter.in.websocket.dto.DeleteMessageCommand;
import com.jeannimi.messenger.adapter.in.websocket.dto.ReadMessageCommand;
import com.jeannimi.messenger.adapter.in.websocket.dto.SendMessageCommand;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.KafkaTestContainer;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.lang.reflect.Type;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.converter.AbstractMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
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
class ChatWebSocketIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(ChatWebSocketIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String CHATS_URL = "/api/chats";
  private static final String PASSWORD = "password123";

  private static final long MESSAGE_TIMEOUT_SECONDS = 3;

  @LocalServerPort private int port;

  @Autowired private MockMvc mockMvc;

  @Autowired private ObjectMapper objectMapper;

  @Autowired private SimpUserRegistry simpUserRegistry;

  private WebSocketStompClient stompClient;

  private ThreadPoolTaskScheduler taskScheduler;

  private final List<StompSession> sessions = new ArrayList<>();

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_chat_websocket_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
    registry.add(
        "spring.kafka.bootstrap-servers", KafkaTestContainer.INSTANCE::getBootstrapServers);
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
    stompClient = new WebSocketStompClient(new StandardWebSocketClient());
    stompClient.setMessageConverter(new JsonStringMessageConverter());
  }

  @AfterEach
  void tearDown() {
    sessions.forEach(
        session -> {
          if (session.isConnected()) {
            session.disconnect();
          }
        });

    sessions.clear();

    if (stompClient != null) {
      stompClient.stop();
    }

    if (taskScheduler != null) {
      taskScheduler.shutdown();
    }
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(ChatWebSocketIT.class);
  }

  @Autowired private ApplicationContext applicationContext;

  @Test
  void shouldSendValidationErrorWhenMessageContentIsBlank() throws Exception {
    TestUser user = registerUser("validation@example.com");

    StompSession session = connect(user.accessToken());

    BlockingQueue<JsonNode> errors = new LinkedBlockingQueue<>();

    subscribe(session, "/user/queue/errors", errors);
    awaitSubscription("/queue/errors", new UserId(user.id()));

    send(session, "/app/chat.send", new SendMessageCommand(UUID.randomUUID(), " "));

    JsonNode error = errors.poll(MESSAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS);

    assertThat(error).isNotNull();
    assertThat(error.path("message").asText()).isEqualTo("Content is required");
  }

  @Test
  void shouldReturnOnlinePresenceForUserWithPrivateChat() throws Exception {
    TestUser requester = registerUser("requester@example.com");
    TestUser target = registerUser("target@example.com");

    createPrivateChat(requester, target);

    connect(target.accessToken());

    StompSession requesterSession = connect(requester.accessToken());

    BlockingQueue<JsonNode> presenceUpdates = new LinkedBlockingQueue<>();

    subscribe(requesterSession, "/app/presence/user/" + target.id(), presenceUpdates);

    JsonNode presence = presenceUpdates.poll(MESSAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS);

    assertThat(presence).isNotNull();
    assertThat(presence.path("userId").asText()).isEqualTo(target.id().toString());
    assertThat(presence.path("online").asBoolean()).isTrue();
  }

  @Test
  void shouldDeleteMessageAndPublishDeletedEvent() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, member1, member2);

    StompSession sender = connect(admin.accessToken());
    StompSession receiver = connect(member1.accessToken());

    String destination = "/topic/chat/" + chatId;

    BlockingQueue<JsonNode> events = new LinkedBlockingQueue<>();

    subscribe(receiver, destination, events);
    awaitSubscription(destination, new UserId(member1.id()));

    send(sender, "/app/chat.send", new SendMessageCommand(chatId, "Message to delete"));

    JsonNode createdEvent = events.poll(MESSAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS);

    assertThat(createdEvent).isNotNull();
    assertThat(createdEvent.path("type").asText()).isEqualTo("MESSAGE_CREATED");

    UUID messageId = UUID.fromString(createdEvent.path("payload").path("id").asText());

    send(sender, "/app/chat.delete", new DeleteMessageCommand(chatId, messageId));

    JsonNode deletedEvent = awaitEvent(events, "MESSAGE_DELETED");

    assertThat(deletedEvent).isNotNull();
    assertThat(deletedEvent.path("type").asText()).isEqualTo("MESSAGE_DELETED");
    assertThat(deletedEvent.path("payload").path("messageId").asText())
        .isEqualTo(messageId.toString());

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> assertThat(messageExists(messageId)).isFalse());
  }

  @Test
  void shouldConnectWhenAccessTokenIsValid() throws Exception {
    TestUser user = registerUser("user@example.com");

    StompSession session = connect(user.accessToken());

    assertThat(session.isConnected()).isTrue();
  }

  @Test
  void shouldRejectConnectionWithoutToken() {
    assertConnectionRejected(null);
  }

  @Test
  void shouldRejectConnectionWithInvalidToken() {
    assertConnectionRejected("invalid.jwt.token");
  }

  @Test
  void shouldSendMessageAndPersistIt() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, member1, member2);

    StompSession sender = connect(admin.accessToken());

    String content = "Hello from WebSocket";

    send(sender, "/app/chat.send", new SendMessageCommand(chatId, content));

    assertThat(awaitMessageCount(chatId, admin.id())).isEqualTo(1);
  }

  @Test
  void shouldReceiveMessageFromChatTopic() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, member1, member2);

    StompSession sender = connect(admin.accessToken());
    StompSession receiver = connect(member1.accessToken());

    BlockingQueue<JsonNode> receivedMessages = new LinkedBlockingQueue<>();

    String destination = "/topic/chat/" + chatId;

    subscribe(receiver, destination, receivedMessages);

    awaitSubscription(destination, new UserId(member1.id()));

    send(sender, "/app/chat.send", new SendMessageCommand(chatId, "Hello"));

    JsonNode event = receivedMessages.poll(MESSAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS);

    assertThat(event).isNotNull();
    assertThat(event.toString()).contains("MESSAGE_CREATED");
  }

  @Test
  void shouldNotReceiveMessagesFromChatWithoutMembership() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser outsider = registerUser("outsider@example.com");

    UUID chatId = createGroup(admin, member1, member2);

    StompSession sender = connect(admin.accessToken());
    StompSession outsiderSession = connect(outsider.accessToken());

    BlockingQueue<JsonNode> receivedMessages = new LinkedBlockingQueue<>();

    String destination = "/topic/chat/" + chatId;

    subscribe(outsiderSession, destination, receivedMessages);

    awaitSubscriptionRejected(destination, new UserId(outsider.id()));

    send(sender, "/app/chat.send", new SendMessageCommand(chatId, "Secret message"));

    JsonNode event = receivedMessages.poll(500, TimeUnit.MILLISECONDS);

    assertThat(event).isNull();
  }

  @Test
  void shouldReceiveErrorWhenSendingMessageToForbiddenChat() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");
    TestUser outsider = registerUser("outsider@example.com");

    UUID chatId = createGroup(admin, member1, member2);

    StompSession outsiderSession = connect(outsider.accessToken());

    BlockingQueue<JsonNode> errors = new LinkedBlockingQueue<>();

    subscribe(outsiderSession, "/user/queue/errors", errors);

    awaitSubscription("/queue/errors", new UserId(outsider.id()));

    send(outsiderSession, "/app/chat.send", new SendMessageCommand(chatId, "Unauthorized message"));

    JsonNode error = errors.poll(MESSAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS);

    assertThat(error).isNotNull();
    assertThat(error.hasNonNull("message")).isTrue();
    assertThat(error.get("message").asText()).isEqualTo("You are not a member of this chat");
  }

  @Test
  void shouldReceiveChatListUpdate() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, member1, member2);

    StompSession sender = connect(admin.accessToken());
    StompSession receiver = connect(member1.accessToken());

    BlockingQueue<JsonNode> chatUpdates = new LinkedBlockingQueue<>();

    String destination = "/topic/user/" + member1.id() + "/chats";

    subscribe(receiver, destination, chatUpdates);

    awaitSubscription(destination, new UserId(member1.id()));

    send(sender, "/app/chat.send", new SendMessageCommand(chatId, "Chat list update"));

    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(MESSAGE_TIMEOUT_SECONDS);

    JsonNode event = null;

    while (System.nanoTime() < deadline) {
      long remaining = deadline - System.nanoTime();

      JsonNode received = chatUpdates.poll(remaining, TimeUnit.NANOSECONDS);

      if (received == null) {
        break;
      }

      if ("MESSAGE_CREATED".equals(received.path("type").asText())) {
        event = received;
        break;
      }
    }

    assertThat(event).isNotNull();
    assertThat(event.path("type").asText()).isEqualTo("MESSAGE_CREATED");
  }

  @Test
  void shouldMarkMessageAsReadAndPublishReadEvent() throws Exception {
    TestUser admin = registerUser("admin@example.com");
    TestUser member1 = registerUser("member1@example.com");
    TestUser member2 = registerUser("member2@example.com");

    UUID chatId = createGroup(admin, member1, member2);

    StompSession sender = connect(admin.accessToken());
    StompSession receiver = connect(member1.accessToken());

    String destination = "/topic/chat/" + chatId;

    BlockingQueue<JsonNode> receivedMessages = new LinkedBlockingQueue<>();

    subscribe(receiver, destination, receivedMessages);

    awaitSubscription(destination, new UserId(member1.id()));

    send(sender, "/app/chat.send", new SendMessageCommand(chatId, "Message to read"));

    JsonNode createdEvent = receivedMessages.poll(MESSAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS);

    assertThat(createdEvent).isNotNull();
    assertThat(createdEvent.toString()).contains("MESSAGE_CREATED");

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> assertThat(getLastMessageId(chatId)).isNotNull());

    UUID messageId = getLastMessageId(chatId);

    BlockingQueue<JsonNode> readEvents = new LinkedBlockingQueue<>();

    subscribe(sender, destination, readEvents);

    awaitSubscription(destination, new UserId(admin.id()));

    send(receiver, "/app/chat.read", new ReadMessageCommand(messageId, chatId));

    JsonNode readEvent = readEvents.poll(MESSAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS);

    assertThat(readEvent).isNotNull();
    assertThat(readEvent.toString()).contains("MESSAGE_READ");

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> assertThat(getLastReadMessageId(chatId, member1.id())).isEqualTo(messageId));
  }

  private StompSession connect(String accessToken) throws Exception {
    StompHeaders connectHeaders = new StompHeaders();

    if (accessToken != null) {
      connectHeaders.add(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
    }

    StompSession session =
        stompClient
            .connectAsync(
                URI.create("ws://localhost:" + port + "/ws"),
                new WebSocketHttpHeaders(),
                connectHeaders,
                new StompSessionHandlerAdapter() {})
            .get(5, TimeUnit.SECONDS);

    sessions.add(session);

    return session;
  }

  private void assertConnectionRejected(String token) {
    StompHeaders headers = new StompHeaders();

    if (token != null) {
      headers.add(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    var future =
        stompClient.connectAsync(
            URI.create("ws://localhost:" + port + "/ws"),
            new WebSocketHttpHeaders(),
            headers,
            new StompSessionHandlerAdapter() {});

    assertThatThrownBy(() -> future.get(3, TimeUnit.SECONDS))
        .isInstanceOfAny(ExecutionException.class, TimeoutException.class);

    future.cancel(true);
  }

  private void subscribe(
      StompSession session, String destination, BlockingQueue<JsonNode> messages) {
    session.subscribe(
        destination,
        new StompFrameHandler() {
          @Override
          public Type getPayloadType(StompHeaders headers) {
            return String.class;
          }

          @Override
          public void handleFrame(StompHeaders headers, Object payload) {
            try {
              messages.add(objectMapper.readTree((String) payload));
            } catch (JsonProcessingException e) {
              throw new IllegalStateException("Failed to deserialize WebSocket message", e);
            }
          }
        });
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

  private UUID createGroup(TestUser admin, TestUser member1, TestUser member2) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(CHATS_URL)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createGroupRequest(member1.id(), member2.id())))
            .andExpect(status().isCreated())
            .andReturn();

    return UUID.fromString(
        com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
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

  private String createGroupRequest(UUID member1, UUID member2) {
    return """
            {
              "name": "WebSocket Test Group",
              "memberIds": ["%s", "%s"]
            }
            """
        .formatted(member1, member2);
  }

  private int awaitMessageCount(UUID chatId, UUID senderId) throws InterruptedException {

    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(MESSAGE_TIMEOUT_SECONDS);

    while (System.nanoTime() < deadline) {
      Integer count =
          jdbcTemplate.queryForObject(
              """
          SELECT COUNT(*)
          FROM messages
          WHERE chat_id = ?
            AND sender_id = ?
          """,
              Integer.class,
              chatId,
              senderId);

      if (count != null && count > 0) {
        return count;
      }

      TimeUnit.MILLISECONDS.sleep(50);
    }

    return 0;
  }

  private void awaitSubscription(String destination, UserId userId) {
    String expectedPrincipalName = new WsUserPrincipal(userId).toString();

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> {
              SimpUser user =
                  simpUserRegistry.getUsers().stream()
                      .filter(candidate -> candidate.getName().equals(expectedPrincipalName))
                      .findFirst()
                      .orElseThrow(
                          () ->
                              new AssertionError(
                                  "User not found in SimpUserRegistry: " + expectedPrincipalName));

              assertThat(user.getSessions())
                  .anySatisfy(
                      userSession ->
                          assertThat(userSession.getSubscriptions())
                              .anyMatch(
                                  subscription ->
                                      subscription.getDestination().contains(destination)));
            });
  }

  private void awaitSubscriptionRejected(String destination, UserId userId) {
    String expectedPrincipalName = new WsUserPrincipal(userId).toString();

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> {
              SimpUser user =
                  simpUserRegistry.getUsers().stream()
                      .filter(candidate -> candidate.getName().equals(expectedPrincipalName))
                      .findFirst()
                      .orElseThrow(
                          () ->
                              new AssertionError(
                                  "User not found in SimpUserRegistry: " + expectedPrincipalName));

              assertThat(user.getSessions())
                  .noneSatisfy(
                      userSession ->
                          assertThat(userSession.getSubscriptions())
                              .anyMatch(
                                  subscription ->
                                      subscription.getDestination().equals(destination)));
            });
  }

  private UUID getLastMessageId(UUID chatId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT id
        FROM messages
        WHERE chat_id = ?
        ORDER BY created_at DESC
        LIMIT 1
        """,
        UUID.class,
        chatId);
  }

  private UUID getLastReadMessageId(UUID chatId, UUID userId) {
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

  private void send(StompSession session, String destination, Object payload)
      throws JsonProcessingException {
    StompHeaders headers = new StompHeaders();
    headers.setDestination(destination);
    headers.setContentType(MediaType.APPLICATION_JSON);

    session.send(headers, objectMapper.writeValueAsString(payload));
  }

  private static class JsonStringMessageConverter extends AbstractMessageConverter {

    JsonStringMessageConverter() {
      super(MediaType.APPLICATION_JSON);
    }

    @Override
    protected boolean supports(Class<?> clazz) {
      return String.class.isAssignableFrom(clazz);
    }

    @Override
    protected Object convertFromInternal(
        Message<?> message, Class<?> targetClass, Object conversionHint) {
      return new String((byte[]) message.getPayload(), StandardCharsets.UTF_8);
    }

    @Override
    protected Object convertToInternal(
        Object payload, MessageHeaders headers, Object conversionHint) {
      return payload.toString().getBytes(StandardCharsets.UTF_8);
    }
  }

  private void createPrivateChat(TestUser sender, TestUser recipient) throws Exception {
    mockMvc
        .perform(
            post("/api/private-messages/" + recipient.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + sender.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                  {
                    "content": "Private chat test message"
                  }
                  """))
        .andExpect(status().isCreated());
  }

  private JsonNode awaitEvent(BlockingQueue<JsonNode> events, String expectedType)
      throws InterruptedException {

    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(MESSAGE_TIMEOUT_SECONDS);

    while (System.nanoTime() < deadline) {
      long remaining = deadline - System.nanoTime();

      JsonNode event = events.poll(remaining, TimeUnit.NANOSECONDS);

      if (event == null) {
        break;
      }

      if (expectedType.equals(event.path("type").asText())) {
        return event;
      }
    }

    return null;
  }

  private boolean messageExists(UUID messageId) {
    Integer count =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM messages WHERE id = ?", Integer.class, messageId);

    return count != null && count > 0;
  }

  private record TestUser(UUID id, String accessToken) {}
}
