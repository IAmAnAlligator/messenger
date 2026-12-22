package com.jeannimi.messenger.adapter.in.security.websocket;

import static com.jeannimi.messenger.application.auth.AuthTokenConstants.ACCESS_TOKEN_TYPE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.adapter.in.websocket.presence.PresenceBroadcaster;
import com.jeannimi.messenger.application.chat.dto.ChatResult;
import com.jeannimi.messenger.application.chat.service.ChatService;
import com.jeannimi.messenger.application.port.out.security.TokenServicePort;
import com.jeannimi.messenger.application.presence.service.UserPresenceService;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class JwtChannelInterceptorTest {

  private static final String ACCESS_TOKEN = "valid-access-token";
  private static final String REFRESH_TOKEN = "valid-refresh-token";

  private static final UserId USER_ID =
      new UserId(UUID.fromString("01912345-6789-7abc-8def-012345678901"));

  private static final UserId TARGET_USER_ID =
      new UserId(UUID.fromString("01912345-6789-7abc-8def-012345678902"));

  private static final ChatId CHAT_ID =
      new ChatId(UUID.fromString("01912345-6789-7abc-8def-012345678903"));

  @Mock private TokenServicePort tokenService;

  @Mock private ChatService chatService;

  @Mock private UserPresenceService userPresenceService;

  @Mock private PresenceBroadcaster presenceBroadcaster;

  @Mock private MessageChannel channel;

  private JwtChannelInterceptor interceptor;

  @BeforeEach
  void setUp() {
    interceptor =
        new JwtChannelInterceptor(
            tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldReturnMessageWhenStompAccessorIsMissing() {
    SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create();

    Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    verifyNoInteractions(tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldIgnoreCommandsOtherThanConnectAndSubscribe() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.SEND);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    verifyNoInteractions(tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  // ---------------------------------------------------------------------------
  // CONNECT
  // ---------------------------------------------------------------------------

  @Test
  void shouldAuthenticateAndRegisterSessionWhenConnectTokenIsValid() {
    String sessionId = "session-123";

    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId(sessionId);
    accessor.setNativeHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    Message<?> message = createMessage(accessor);

    mockValidAccessToken();
    when(userPresenceService.registerSession(sessionId, USER_ID)).thenReturn(true);

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    Authentication authentication = (Authentication) accessor.getUser();

    assertNotNull(authentication);
    assertInstanceOf(WsUserPrincipal.class, authentication.getPrincipal());

    WsUserPrincipal principal = (WsUserPrincipal) authentication.getPrincipal();

    assertEquals(USER_ID, principal.userId());

    verify(tokenService).isTokenValid(ACCESS_TOKEN);
    verify(tokenService).extractTokenType(ACCESS_TOKEN);
    verify(tokenService).extractUserId(ACCESS_TOKEN);

    verify(userPresenceService).registerSession(sessionId, USER_ID);
    verify(presenceBroadcaster).publish(USER_ID, true);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldNotPublishPresenceWhenUserWasAlreadyOnline() {
    String sessionId = "session-123";

    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId(sessionId);
    accessor.setNativeHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    Message<?> message = createMessage(accessor);

    mockValidAccessToken();
    when(userPresenceService.registerSession(sessionId, USER_ID)).thenReturn(false);

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    verify(userPresenceService).registerSession(sessionId, USER_ID);
    verifyNoInteractions(presenceBroadcaster);
  }

  @Test
  void shouldRejectConnectWhenAuthorizationHeaderIsMissing() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId("session-123");

    Message<?> message = createMessage(accessor);

    assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, channel));

    verifyNoInteractions(tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldRejectConnectWhenAuthorizationHeaderDoesNotUseBearerScheme() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId("session-123");
    accessor.setNativeHeader("Authorization", "Basic credentials");

    Message<?> message = createMessage(accessor);

    assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, channel));

    verifyNoInteractions(tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldRejectConnectWhenBearerTokenIsBlank() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId("session-123");
    accessor.setNativeHeader("Authorization", "Bearer ");

    Message<?> message = createMessage(accessor);

    assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, channel));

    verifyNoInteractions(tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldRejectConnectWhenTokenIsInvalid() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId("session-123");
    accessor.setNativeHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    Message<?> message = createMessage(accessor);

    when(tokenService.isTokenValid(ACCESS_TOKEN)).thenReturn(false);

    assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, channel));

    verify(tokenService).isTokenValid(ACCESS_TOKEN);
    verify(tokenService, never()).extractTokenType(anyString());

    verifyNoInteractions(chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldRejectConnectWhenTokenIsNotAccessToken() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId("session-123");
    accessor.setNativeHeader("Authorization", "Bearer " + REFRESH_TOKEN);

    Message<?> message = createMessage(accessor);

    when(tokenService.isTokenValid(REFRESH_TOKEN)).thenReturn(true);
    when(tokenService.extractTokenType(REFRESH_TOKEN)).thenReturn("REFRESH");

    assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, channel));

    verify(tokenService).isTokenValid(REFRESH_TOKEN);
    verify(tokenService).extractTokenType(REFRESH_TOKEN);
    verify(tokenService, never()).extractUserId(anyString());

    verifyNoInteractions(chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldRejectConnectWhenTokenDoesNotContainUserId() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId("session-123");
    accessor.setNativeHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    Message<?> message = createMessage(accessor);

    when(tokenService.isTokenValid(ACCESS_TOKEN)).thenReturn(true);
    when(tokenService.extractTokenType(ACCESS_TOKEN)).thenReturn(ACCESS_TOKEN_TYPE);
    when(tokenService.extractUserId(ACCESS_TOKEN)).thenReturn(null);

    assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, channel));

    verifyNoInteractions(chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldRejectConnectWhenSessionIdIsNull() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setNativeHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    Message<?> message = createMessage(accessor);

    mockValidAccessToken();

    assertThrows(IllegalStateException.class, () -> interceptor.preSend(message, channel));

    verify(tokenService).extractUserId(ACCESS_TOKEN);
    verifyNoInteractions(chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldPropagateExceptionWhenSessionRegistrationFails() {
    String sessionId = "session-123";

    StompHeaderAccessor accessor = createAccessor(StompCommand.CONNECT);
    accessor.setSessionId(sessionId);
    accessor.setNativeHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    Message<?> message = createMessage(accessor);

    mockValidAccessToken();

    IllegalStateException exception = new IllegalStateException("Session registration failed");

    when(userPresenceService.registerSession(sessionId, USER_ID)).thenThrow(exception);

    IllegalStateException result =
        assertThrows(IllegalStateException.class, () -> interceptor.preSend(message, channel));

    assertSame(exception, result);

    verify(userPresenceService).registerSession(sessionId, USER_ID);
    verifyNoInteractions(presenceBroadcaster, chatService);
  }

  // ---------------------------------------------------------------------------
  // SUBSCRIBE: chat destinations
  // ---------------------------------------------------------------------------

  @Test
  void shouldAllowChatSubscriptionWhenUserIsParticipant() {
    StompHeaderAccessor accessor =
        createSubscribeAccessor("/topic/chat/" + CHAT_ID.value(), USER_ID);

    Message<?> message = createMessage(accessor);

    when(chatService.isParticipant(CHAT_ID, USER_ID)).thenReturn(true);

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    verify(chatService).isParticipant(CHAT_ID, USER_ID);
  }

  @Test
  void shouldRejectChatSubscriptionWhenUserIsNotParticipant() {
    StompHeaderAccessor accessor =
        createSubscribeAccessor("/topic/chat/" + CHAT_ID.value(), USER_ID);

    Message<?> message = createMessage(accessor);

    when(chatService.isParticipant(CHAT_ID, USER_ID)).thenReturn(false);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verify(chatService).isParticipant(CHAT_ID, USER_ID);
  }

  @Test
  void shouldRejectChatSubscriptionWhenDestinationContainsInvalidChatId() {
    StompHeaderAccessor accessor = createSubscribeAccessor("/topic/chat/invalid-id", USER_ID);

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectChatSubscriptionWhenDestinationHasInvalidStructure() {
    StompHeaderAccessor accessor =
        createSubscribeAccessor("/topic/chat/" + CHAT_ID.value() + "/extra", USER_ID);

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  // ---------------------------------------------------------------------------
  // SUBSCRIBE: user chat destinations
  // ---------------------------------------------------------------------------

  @Test
  void shouldAllowUserChatSubscriptionWhenUserSubscribesToOwnDestination() {
    String destination = "/topic/user/" + USER_ID.value() + "/chats";

    StompHeaderAccessor accessor = createSubscribeAccessor(destination, USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectUserChatSubscriptionWhenUserSubscribesToAnotherUserDestination() {
    String destination = "/topic/user/" + TARGET_USER_ID.value() + "/chats";

    StompHeaderAccessor accessor = createSubscribeAccessor(destination, USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectUserChatSubscriptionWhenTargetUserIdIsInvalid() {
    StompHeaderAccessor accessor = createSubscribeAccessor("/topic/user/invalid-id/chats", USER_ID);

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectUserChatSubscriptionWhenDestinationHasInvalidStructure() {
    StompHeaderAccessor accessor =
        createSubscribeAccessor("/topic/user/" + USER_ID.value() + "/messages", USER_ID);

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  // ---------------------------------------------------------------------------
  // SUBSCRIBE: presence destinations
  // ---------------------------------------------------------------------------

  @Test
  void shouldAllowPresenceSubscriptionWhenPrivateChatExists() {
    String destination = "/topic/presence/user/" + TARGET_USER_ID.value();

    StompHeaderAccessor accessor = createSubscribeAccessor(destination, USER_ID);
    Message<?> message = createMessage(accessor);

    when(chatService.findPrivateChat(USER_ID, TARGET_USER_ID))
        .thenReturn(Optional.of(mock(ChatResult.class)));

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    verify(chatService).findPrivateChat(USER_ID, TARGET_USER_ID);
  }

  @Test
  void shouldRejectPresenceSubscriptionWhenPrivateChatDoesNotExist() {
    String destination = "/topic/presence/user/" + TARGET_USER_ID.value();

    StompHeaderAccessor accessor = createSubscribeAccessor(destination, USER_ID);
    Message<?> message = createMessage(accessor);

    when(chatService.findPrivateChat(USER_ID, TARGET_USER_ID)).thenReturn(Optional.empty());

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verify(chatService).findPrivateChat(USER_ID, TARGET_USER_ID);
  }

  @Test
  void shouldRejectPresenceSubscriptionToOwnPresence() {
    String destination = "/topic/presence/user/" + USER_ID.value();

    StompHeaderAccessor accessor = createSubscribeAccessor(destination, USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectPresenceSubscriptionWhenTargetUserIdIsInvalid() {
    StompHeaderAccessor accessor =
        createSubscribeAccessor("/topic/presence/user/invalid-id", USER_ID);

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectPresenceSubscriptionWhenDestinationHasInvalidStructure() {
    StompHeaderAccessor accessor =
        createSubscribeAccessor("/topic/presence/" + TARGET_USER_ID.value(), USER_ID);

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldAllowAppPresenceSubscriptionWhenPrivateChatExists() {
    String destination = "/app/presence/user/" + TARGET_USER_ID.value();

    StompHeaderAccessor accessor = createSubscribeAccessor(destination, USER_ID);
    Message<?> message = createMessage(accessor);

    when(chatService.findPrivateChat(USER_ID, TARGET_USER_ID))
        .thenReturn(Optional.of(mock(ChatResult.class)));

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    verify(chatService).findPrivateChat(USER_ID, TARGET_USER_ID);
  }

  @Test
  void shouldRejectAppPresenceSubscriptionWhenPrivateChatDoesNotExist() {
    String destination = "/app/presence/user/" + TARGET_USER_ID.value();

    StompHeaderAccessor accessor = createSubscribeAccessor(destination, USER_ID);
    Message<?> message = createMessage(accessor);

    when(chatService.findPrivateChat(USER_ID, TARGET_USER_ID)).thenReturn(Optional.empty());

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verify(chatService).findPrivateChat(USER_ID, TARGET_USER_ID);
  }

  @Test
  void shouldRejectAppPresenceSubscriptionToOwnPresence() {
    String destination = "/app/presence/user/" + USER_ID.value();

    StompHeaderAccessor accessor = createSubscribeAccessor(destination, USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectAppPresenceSubscriptionWhenTargetUserIdIsInvalid() {
    StompHeaderAccessor accessor =
        createSubscribeAccessor("/app/presence/user/invalid-id", USER_ID);

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectAppPresenceSubscriptionWhenDestinationHasInvalidStructure() {
    StompHeaderAccessor accessor =
        createSubscribeAccessor("/app/presence/" + TARGET_USER_ID.value(), USER_ID);

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  // ---------------------------------------------------------------------------
  // SUBSCRIBE: public destinations
  // ---------------------------------------------------------------------------

  @Test
  void shouldRejectPublicChatDeletedDestination() {
    StompHeaderAccessor accessor = createSubscribeAccessor("/topic/chat.deleted", USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectPublicChatCreatedDestination() {
    StompHeaderAccessor accessor = createSubscribeAccessor("/topic/chat.created", USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  // ---------------------------------------------------------------------------
  // SUBSCRIBE: unknown destinations
  // ---------------------------------------------------------------------------

  @Test
  void shouldRejectUnknownTopicDestinationWhenPrincipalExists() {
    StompHeaderAccessor accessor = createSubscribeAccessor("/topic/notifications", USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectUnknownQueueDestinationWhenPrincipalExists() {
    StompHeaderAccessor accessor = createSubscribeAccessor("/queue/notifications", USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectSubscribeWhenPrincipalIsMissing() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.SUBSCRIBE);
    accessor.setDestination("/topic/chat/" + CHAT_ID.value());

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectSubscribeWhenPrincipalHasUnexpectedType() {
    StompHeaderAccessor accessor = createAccessor(StompCommand.SUBSCRIBE);

    accessor.setDestination("/topic/chat/" + CHAT_ID.value());
    accessor.setUser(() -> "unexpected-principal");

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectSubscribeWhenDestinationIsNull() {
    StompHeaderAccessor accessor = createSubscribeAccessor(null, USER_ID);
    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(chatService);
  }

  @Test
  void shouldRejectSubscriptionWhenAuthenticationContainsUnexpectedPrincipal() {
    Authentication authentication =
        new UsernamePasswordAuthenticationToken("unexpected-principal", null, List.of());

    StompHeaderAccessor accessor = createAccessor(StompCommand.SUBSCRIBE);
    accessor.setUser(authentication);
    accessor.setDestination("/topic/chat/" + CHAT_ID.value());

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldRejectSubscriptionWhenAuthenticationPrincipalIsNull() {
    Authentication authentication = mock(Authentication.class);
    when(authentication.getPrincipal()).thenReturn(null);

    StompHeaderAccessor accessor = createAccessor(StompCommand.SUBSCRIBE);
    accessor.setUser(authentication);
    accessor.setDestination("/topic/chat/" + CHAT_ID.value());

    Message<?> message = createMessage(accessor);

    Message<?> result = interceptor.preSend(message, channel);

    assertNull(result);

    verifyNoInteractions(tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldReturnMessageWhenStompCommandIsNull() {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
    accessor.setHeader("stompCommand", null);

    Message<?> message = createMessage(accessor);

    assertNull(accessor.getCommand());

    Message<?> result = interceptor.preSend(message, channel);

    assertSame(message, result);

    verifyNoInteractions(tokenService, chatService, userPresenceService, presenceBroadcaster);
  }

  // ---------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------

  private void mockValidAccessToken() {
    when(tokenService.isTokenValid(ACCESS_TOKEN)).thenReturn(true);
    when(tokenService.extractTokenType(ACCESS_TOKEN)).thenReturn(ACCESS_TOKEN_TYPE);
    when(tokenService.extractUserId(ACCESS_TOKEN)).thenReturn(USER_ID);
  }

  private StompHeaderAccessor createAccessor(StompCommand command) {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
    accessor.setLeaveMutable(true);
    return accessor;
  }

  private StompHeaderAccessor createSubscribeAccessor(String destination, UserId userId) {
    StompHeaderAccessor accessor = createAccessor(StompCommand.SUBSCRIBE);

    accessor.setDestination(destination);

    WsUserPrincipal principal = new WsUserPrincipal(userId);

    Authentication authentication = new UsernamePasswordAuthenticationToken(principal, null);

    accessor.setUser(authentication);

    return accessor;
  }

  private Message<?> createMessage(StompHeaderAccessor accessor) {
    return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
  }
}
