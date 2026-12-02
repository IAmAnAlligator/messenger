package com.jeannimi.messenger.adapter.in.security.websocket;

import static com.jeannimi.messenger.application.auth.AuthTokenConstants.ACCESS_TOKEN_TYPE;

import com.jeannimi.messenger.adapter.in.websocket.presence.PresenceBroadcaster;
import com.jeannimi.messenger.application.chat.service.ChatService;
import com.jeannimi.messenger.application.port.out.security.TokenServicePort;
import com.jeannimi.messenger.application.presence.service.UserPresenceService;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.user.UserId;
import java.security.Principal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtChannelInterceptor implements ChannelInterceptor {

  private static final String BEARER_PREFIX = "Bearer ";

  private final TokenServicePort tokenService;
  private final ChatService chatService;
  private final UserPresenceService userPresenceService;
  private final PresenceBroadcaster presenceBroadcaster;

  @Override
  public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {

    Objects.requireNonNull(message, "message");
    Objects.requireNonNull(channel, "channel");

    StompHeaderAccessor accessor =
        MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

    if (accessor == null) {
      return message;
    }

    StompCommand command = accessor.getCommand();

    if (command == null) {
      return message;
    }

    switch (command) {
      case CONNECT -> handleConnect(accessor);

      case SUBSCRIBE -> {
        if (!handleSubscribe(accessor)) {
          return null;
        }
      }

      default -> {
        // Ignore other STOMP commands.
      }
    }

    return message;
  }

  private String getToken(StompHeaderAccessor accessor) {

    try {
      return extractToken(accessor);
    } catch (IllegalArgumentException e) {
      log.warn("WS CONNECT missing/invalid token");
      throw e;
    }
  }

  private UserId getUserId(String token) {

    if (!tokenService.isTokenValid(token)) {
      throw new IllegalArgumentException("Invalid or expired JWT");
    }

    String tokenType = tokenService.extractTokenType(token);

    if (!ACCESS_TOKEN_TYPE.equals(tokenType)) {
      throw new IllegalArgumentException("Invalid token type");
    }

    UserId userId = tokenService.extractUserId(token);

    if (userId == null) {
      throw new IllegalArgumentException("JWT does not contain user id");
    }

    return userId;
  }

  private void handleConnect(StompHeaderAccessor accessor) {

    String token = getToken(accessor);
    UserId userId = getUserId(token);

    WsUserPrincipal principal = new WsUserPrincipal(userId);

    Authentication authentication =
        new UsernamePasswordAuthenticationToken(principal, null, List.of());

    accessor.setUser(authentication);

    String sessionId = accessor.getSessionId();

    if (sessionId == null) {
      throw new IllegalStateException("WebSocket session ID must not be null");
    }

    boolean becameOnline = userPresenceService.registerSession(sessionId, userId);

    if (becameOnline) {
      presenceBroadcaster.publish(userId, true);
    }

    log.info("WS CONNECTED userId={} sessionId={}", userId, sessionId);
  }

  private boolean handleSubscribe(StompHeaderAccessor accessor) {

    WsUserPrincipal principal = extractPrincipal(accessor);
    String destination = accessor.getDestination();

    log.info("WS SUBSCRIBE destination={} principal={}", destination, principal);

    if (principal == null) {
      log.warn("WS SUBSCRIBE without principal");
      return false;
    }

    if (destination == null) {
      return false;
    }

    if (isPublicDestination(destination)) {
      return true;
    }

    if (isPresenceDestination(destination)) {
      return isPresenceSubscriptionAllowed(destination, principal);
    }

    if (!isChatDestination(destination)) {
      return true;
    }

    return isChatSubscriptionAllowed(destination, principal);
  }

  private boolean isPublicDestination(String destination) {

    return "/topic/chat.deleted".equals(destination) || "/topic/chat.created".equals(destination);
  }

  private boolean isChatDestination(String destination) {

    return destination.startsWith("/topic/chat/");
  }

  private boolean isPresenceDestination(String destination) {
    return destination.startsWith("/topic/presence/")
        || destination.startsWith("/app/presence/user/");
  }

  private boolean isPresenceSubscriptionAllowed(String destination, WsUserPrincipal principal) {

    String[] parts = destination.split("/");

    boolean isTopic = destination.startsWith("/topic/");
    boolean isApp = destination.startsWith("/app/");

    if (parts.length != 5
        || !("topic".equals(parts[1]) || "app".equals(parts[1]))
        || !"presence".equals(parts[2])
        || !"user".equals(parts[3])
        || !(isTopic || isApp)) {
      return false;
    }

    UserId targetUserId;

    try {
      targetUserId = new UserId(UUID.fromString(parts[4]));
    } catch (IllegalArgumentException e) {
      return false;
    }

    if (targetUserId.equals(principal.userId())) {
      return false;
    }

    boolean hasPrivateChat =
        chatService.findPrivateChat(principal.userId(), targetUserId).isPresent();

    log.info(
        "WS PRESENCE SUBSCRIBE userId={} targetUserId={} allowed={}",
        principal.userId(),
        targetUserId,
        hasPrivateChat);

    return hasPrivateChat;
  }

  private boolean isChatSubscriptionAllowed(String destination, WsUserPrincipal principal) {

    ChatId chatId = extractChatId(destination);

    boolean isMember = chatService.isParticipant(chatId, principal.userId());

    log.info(
        "WS SUBSCRIBE permission userId={} chatId={} isMember={}",
        principal.userId(),
        chatId,
        isMember);

    if (!isMember) {
      log.warn("WS SUBSCRIBE denied userId={} chatId={}", principal.userId(), chatId);

      return false;
    }

    log.info("WS SUBSCRIBE allowed userId={} chatId={}", principal.userId(), chatId);

    return true;
  }

  private WsUserPrincipal extractPrincipal(StompHeaderAccessor accessor) {

    Principal user = accessor.getUser();

    if (!(user instanceof Authentication authentication)) {
      return null;
    }

    Object principal = authentication.getPrincipal();

    if (!(principal instanceof WsUserPrincipal wsUserPrincipal)) {
      return null;
    }

    return wsUserPrincipal;
  }

  private String extractToken(StompHeaderAccessor accessor) {

    String authHeader = accessor.getFirstNativeHeader("Authorization");

    if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {

      throw new IllegalArgumentException("Invalid Authorization header");
    }

    String token = authHeader.substring(BEARER_PREFIX.length()).trim();

    if (token.isBlank()) {
      throw new IllegalArgumentException("Invalid Authorization header");
    }

    return token;
  }

  private ChatId extractChatId(String destination) {

    String[] parts = destination.split("/");

    if (parts.length != 4 || !"topic".equals(parts[1]) || !"chat".equals(parts[2])) {

      throw new IllegalArgumentException("Invalid chat destination");
    }

    try {

      UUID chatId = UUID.fromString(parts[3]);

      return new ChatId(chatId);

    } catch (IllegalArgumentException e) {

      throw new IllegalArgumentException("Invalid chat id", e);
    }
  }
}
