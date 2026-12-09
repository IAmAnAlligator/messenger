package com.jeannimi.messenger.adapter.in.websocket.presence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.in.security.websocket.WsUserPrincipal;
import com.jeannimi.messenger.adapter.in.websocket.dto.PresenceUpdateRequest;
import com.jeannimi.messenger.application.notification.dto.MessageNotification;
import com.jeannimi.messenger.application.port.in.MessageNotificationUseCase;
import com.jeannimi.messenger.application.presence.service.UserPresenceService;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.UserId;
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
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.kafka.enabled=false",
      "app.kafka.outbox-publisher.enabled=false",
      "app.notification.outbox.enabled=false",
      "file-storage.cleanup.enabled=false",
      "app.mail.from=test@example.com",
      "spring.mail.host=localhost",
      "spring.mail.port=1025",
      "spring.mail.username=test",
      "spring.mail.password=test",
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
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@AutoConfigureMockMvc
class PresenceIntegrationIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(PresenceIntegrationIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String SETTINGS_URL = "/api/notifications/settings";
  private static final String PASSWORD = "password123";

  private static final long MESSAGE_TIMEOUT_SECONDS = 5;

  @LocalServerPort private int port;

  @Autowired private MockMvc mockMvc;

  @Autowired private ObjectMapper objectMapper;

  @Autowired private SimpUserRegistry simpUserRegistry;

  @Autowired private UserPresenceService userPresenceService;

  @Autowired private MessageNotificationUseCase messageNotificationUseCase;

  private WebSocketStompClient stompClient;

  private final List<StompSession> sessions = new ArrayList<>();
  private final List<UserId> registeredUsers = new ArrayList<>();

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_presence_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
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

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () ->
                registeredUsers.forEach(
                    userId -> assertThat(userPresenceService.isOnline(userId)).isFalse()));

    sessions.clear();
    registeredUsers.clear();

    if (stompClient != null) {
      stompClient.stop();
    }
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(PresenceIntegrationIT.class);
  }

  @Test
  void shouldBroadcastOnlineAfterWebSocketConnection() throws Exception {
    TestUser observer = registerUser("observer@example.com");
    TestUser target = registerUser("target@example.com");

    createPrivateChat(observer.id(), target.id());

    StompSession observerSession = connect(observer.accessToken());

    BlockingQueue<JsonNode> presenceEvents = new LinkedBlockingQueue<>();

    subscribePresence(observerSession, target.id(), presenceEvents);

    awaitSubscription("/topic/presence/user/" + target.id(), new UserId(observer.id()));

    connect(target.accessToken());

    JsonNode event = pollPresenceEvent(presenceEvents);

    assertThat(event).isNotNull();
    assertThat(event.path("userId").asText()).isEqualTo(target.id().toString());
    assertThat(event.path("online").asBoolean()).isTrue();

    assertThat(userPresenceService.isOnline(new UserId(target.id()))).isTrue();
  }

  @Test
  void shouldBroadcastOfflineAfterWebSocketDisconnection() throws Exception {
    TestUser observer = registerUser("observer@example.com");
    TestUser target = registerUser("target@example.com");

    createPrivateChat(observer.id(), target.id());

    StompSession observerSession = connect(observer.accessToken());

    BlockingQueue<JsonNode> presenceEvents = new LinkedBlockingQueue<>();

    subscribePresence(observerSession, target.id(), presenceEvents);

    awaitSubscription("/topic/presence/user/" + target.id(), new UserId(observer.id()));

    StompSession targetSession = connect(target.accessToken());

    JsonNode onlineEvent = pollPresenceEvent(presenceEvents);

    assertThat(onlineEvent).isNotNull();
    assertThat(onlineEvent.path("online").asBoolean()).isTrue();

    targetSession.disconnect();

    JsonNode offlineEvent = pollPresenceEvent(presenceEvents);

    assertThat(offlineEvent).isNotNull();
    assertThat(offlineEvent.path("userId").asText()).isEqualTo(target.id().toString());
    assertThat(offlineEvent.path("online").asBoolean()).isFalse();

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> assertThat(userPresenceService.isOnline(new UserId(target.id()))).isFalse());
  }

  @Test
  void shouldBroadcastOnlineAgainAfterReconnection() throws Exception {
    TestUser observer = registerUser("observer@example.com");
    TestUser target = registerUser("target@example.com");

    createPrivateChat(observer.id(), target.id());

    StompSession observerSession = connect(observer.accessToken());

    BlockingQueue<JsonNode> presenceEvents = new LinkedBlockingQueue<>();

    subscribePresence(observerSession, target.id(), presenceEvents);

    awaitSubscription("/topic/presence/user/" + target.id(), new UserId(observer.id()));

    StompSession firstSession = connect(target.accessToken());

    JsonNode firstOnlineEvent = pollPresenceEvent(presenceEvents);

    assertThat(firstOnlineEvent).isNotNull();
    assertThat(firstOnlineEvent.path("online").asBoolean()).isTrue();

    firstSession.disconnect();

    JsonNode offlineEvent = pollPresenceEvent(presenceEvents);

    assertThat(offlineEvent).isNotNull();
    assertThat(offlineEvent.path("online").asBoolean()).isFalse();

    connect(target.accessToken());

    JsonNode secondOnlineEvent = pollPresenceEvent(presenceEvents);

    assertThat(secondOnlineEvent).isNotNull();
    assertThat(secondOnlineEvent.path("userId").asText()).isEqualTo(target.id().toString());
    assertThat(secondOnlineEvent.path("online").asBoolean()).isTrue();

    assertThat(userPresenceService.isOnline(new UserId(target.id()))).isTrue();
  }

  @Test
  void shouldRemainOnlineWhileAnotherWebSocketSessionIsConnected() throws Exception {
    TestUser observer = registerUser("observer@example.com");
    TestUser target = registerUser("target@example.com");

    createPrivateChat(observer.id(), target.id());

    StompSession observerSession = connect(observer.accessToken());

    BlockingQueue<JsonNode> presenceEvents = new LinkedBlockingQueue<>();

    subscribePresence(observerSession, target.id(), presenceEvents);

    awaitSubscription("/topic/presence/user/" + target.id(), new UserId(observer.id()));

    StompSession firstSession = connect(target.accessToken());

    JsonNode onlineEvent = pollPresenceEvent(presenceEvents);

    assertThat(onlineEvent).isNotNull();
    assertThat(onlineEvent.path("online").asBoolean()).isTrue();

    StompSession secondSession = connect(target.accessToken());

    // Повторное подключение не должно порождать второе online-событие.
    assertThat(presenceEvents.poll(500, TimeUnit.MILLISECONDS)).isNull();

    firstSession.disconnect();

    // Пользователь всё ещё подключён через вторую сессию.
    assertThat(presenceEvents.poll(500, TimeUnit.MILLISECONDS)).isNull();
    assertThat(userPresenceService.isOnline(new UserId(target.id()))).isTrue();

    secondSession.disconnect();

    JsonNode offlineEvent = pollPresenceEvent(presenceEvents);

    assertThat(offlineEvent).isNotNull();
    assertThat(offlineEvent.path("userId").asText()).isEqualTo(target.id().toString());
    assertThat(offlineEvent.path("online").asBoolean()).isFalse();

    assertThat(userPresenceService.isOnline(new UserId(target.id()))).isFalse();
  }

  @Test
  void shouldUpdateViewingChatThroughWebSocket() throws Exception {
    TestUser user = registerUser("user@example.com");
    TestUser anotherUser = registerUser("another@example.com");

    UUID chatId = createPrivateChat(user.id(), anotherUser.id());

    StompSession session = connect(user.accessToken());

    UserId userId = new UserId(user.id());
    ChatId domainChatId = new ChatId(chatId);

    assertThat(userPresenceService.isViewingChat(userId, domainChatId)).isFalse();

    send(session, "/app/presence", new PresenceUpdateRequest(chatId.toString(), true));

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> assertThat(userPresenceService.isViewingChat(userId, domainChatId)).isTrue());

    send(session, "/app/presence", new PresenceUpdateRequest(chatId.toString(), false));

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> assertThat(userPresenceService.isViewingChat(userId, domainChatId)).isFalse());
  }

  @Test
  void shouldNotEnqueueNotificationWhenRecipientViewsChat() throws Exception {
    TestUser recipient = registerUser("recipient@example.com");
    TestUser sender = registerUser("sender@example.com");
    TestUser anotherSender = registerUser("another-sender@example.com");

    UUID viewedChatId = createPrivateChat(recipient.id(), sender.id());
    UUID anotherChatId = createPrivateChat(recipient.id(), anotherSender.id());

    enablePrivateChatWebPush(recipient);

    StompSession recipientSession = connect(recipient.accessToken());

    send(
        recipientSession,
        "/app/presence",
        new PresenceUpdateRequest(viewedChatId.toString(), true));

    UserId recipientId = new UserId(recipient.id());

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () ->
                assertThat(userPresenceService.isViewingChat(recipientId, new ChatId(viewedChatId)))
                    .isTrue());

    UUID suppressedEventId = UUID.randomUUID();

    MessageNotification suppressedNotification =
        new MessageNotification(
            new EventId(suppressedEventId),
            new MessageId(UUID.randomUUID()),
            new ChatId(viewedChatId),
            ChatType.PRIVATE,
            null,
            new UserId(sender.id()),
            "Sender",
            List.of(recipientId));

    messageNotificationUseCase.notifyMessageReceived(suppressedNotification);

    assertNotificationCount(suppressedEventId, recipient.id(), 0);

    // Контрольный сценарий: пользователь онлайн, но смотрит другой чат.
    UUID allowedEventId = UUID.randomUUID();

    MessageNotification allowedNotification =
        new MessageNotification(
            new EventId(allowedEventId),
            new MessageId(UUID.randomUUID()),
            new ChatId(anotherChatId),
            ChatType.PRIVATE,
            null,
            new UserId(anotherSender.id()),
            "Another sender",
            List.of(recipientId));

    messageNotificationUseCase.notifyMessageReceived(allowedNotification);

    assertNotificationCount(allowedEventId, recipient.id(), 1);
  }

  private TestUser registerUser(String email) throws Exception {
    var result =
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

    registeredUsers.add(new UserId(userId));

    return new TestUser(userId, accessToken);
  }

  private StompSession connect(String accessToken) throws Exception {
    StompHeaders headers = new StompHeaders();
    headers.add(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);

    StompSession session =
        stompClient
            .connectAsync(
                URI.create("ws://localhost:" + port + "/ws"),
                new WebSocketHttpHeaders(),
                headers,
                new StompSessionHandlerAdapter() {})
            .get(5, TimeUnit.SECONDS);

    sessions.add(session);

    return session;
  }

  private void subscribePresence(
      StompSession session, UUID targetUserId, BlockingQueue<JsonNode> events) {

    subscribe(session, "/topic/presence/user/" + targetUserId, events);
  }

  private void subscribe(StompSession session, String destination, BlockingQueue<JsonNode> events) {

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
              events.add(objectMapper.readTree((String) payload));
            } catch (JsonProcessingException e) {
              throw new IllegalStateException("Failed to deserialize WebSocket message", e);
            }
          }
        });
  }

  private JsonNode pollPresenceEvent(BlockingQueue<JsonNode> events) throws InterruptedException {

    return events.poll(MESSAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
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
                                      destination.equals(subscription.getDestination())));
            });
  }

  private UUID createPrivateChat(UUID firstUserId, UUID secondUserId) {
    UUID chatId = UUID.randomUUID();

    UUID firstMemberId = UUID.randomUUID();
    UUID secondMemberId = UUID.randomUUID();

    UUID first = firstUserId.compareTo(secondUserId) < 0 ? firstUserId : secondUserId;

    UUID second = firstUserId.compareTo(secondUserId) < 0 ? secondUserId : firstUserId;

    String privateKey = first + "_" + second;

    jdbcTemplate.update(
        """
        INSERT INTO chats (
            id,
            name,
            type,
            created_at,
            private_key
        )
        VALUES (?, NULL, 'PRIVATE', CURRENT_TIMESTAMP, ?)
        """,
        chatId,
        privateKey);

    jdbcTemplate.update(
        """
        INSERT INTO chat_members (
            id,
            chat_id,
            user_id,
            role,
            joined_at
        )
        VALUES
            (?, ?, ?, 'ADMIN', CURRENT_TIMESTAMP),
            (?, ?, ?, 'MEMBER', CURRENT_TIMESTAMP)
        """,
        firstMemberId,
        chatId,
        firstUserId,
        secondMemberId,
        chatId,
        secondUserId);

    return chatId;
  }

  private void enablePrivateChatWebPush(TestUser user) throws Exception {
    mockMvc
        .perform(
            patch(SETTINGS_URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "webPushPrivateChatsEnabled": true
                    }
                    """))
        .andExpect(status().isOk());
  }

  private void assertNotificationCount(UUID eventId, UUID recipientId, int expectedCount) {

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> {
              Integer count =
                  jdbcTemplate.queryForObject(
                      """
                      SELECT COUNT(*)
                      FROM notification_outbox
                      WHERE event_id = ?
                        AND recipient_user_id = ?
                        AND channel = 'WEB_PUSH'
                      """,
                      Integer.class,
                      eventId,
                      recipientId);

              assertThat(count).isEqualTo(expectedCount);
            });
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

  private record TestUser(UUID id, String accessToken) {}
}
