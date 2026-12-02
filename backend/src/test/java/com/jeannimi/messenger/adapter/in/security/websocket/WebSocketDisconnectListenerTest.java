package com.jeannimi.messenger.adapter.in.security.websocket;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.adapter.in.websocket.presence.PresenceBroadcaster;
import com.jeannimi.messenger.application.presence.service.UserPresenceService;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@ExtendWith(MockitoExtension.class)
class WebSocketDisconnectListenerTest {

  private static final String SESSION_ID = "session-123";

  private static final UserId USER_ID =
      new UserId(UUID.fromString("01912345-6789-7abc-8def-012345678901"));

  @Mock private UserPresenceService userPresenceService;

  @Mock private PresenceBroadcaster presenceBroadcaster;

  @InjectMocks private WebSocketDisconnectListener listener;

  private SessionDisconnectEvent createDisconnectEvent(String sessionId) {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.DISCONNECT);

    accessor.setSessionId(sessionId);

    Message<byte[]> message =
        MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

    return new SessionDisconnectEvent(this, message, sessionId, null);
  }

  @Test
  void shouldPublishOfflineWhenUserSessionIsRemoved() {
    SessionDisconnectEvent event = createDisconnectEvent(SESSION_ID);

    when(userPresenceService.removeSession(SESSION_ID)).thenReturn(Optional.of(USER_ID));

    listener.handleDisconnect(event);

    verify(userPresenceService).removeSession(SESSION_ID);
    verify(presenceBroadcaster).publish(USER_ID, false);

    verifyNoMoreInteractions(userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldNotPublishOfflineWhenSessionIsNotFound() {
    SessionDisconnectEvent event = createDisconnectEvent(SESSION_ID);

    when(userPresenceService.removeSession(SESSION_ID)).thenReturn(Optional.empty());

    listener.handleDisconnect(event);

    verify(userPresenceService).removeSession(SESSION_ID);
    verifyNoInteractions(presenceBroadcaster);

    verifyNoMoreInteractions(userPresenceService);
  }

  @Test
  void shouldReturnWithoutRemovingSessionWhenSessionIdIsNull() {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.DISCONNECT);

    Message<byte[]> message =
        MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

    SessionDisconnectEvent event = mock(SessionDisconnectEvent.class);

    when(event.getMessage()).thenReturn(message);

    assertDoesNotThrow(() -> listener.handleDisconnect(event));

    verifyNoInteractions(userPresenceService, presenceBroadcaster);
  }

  @Test
  void shouldRemoveOnlyDisconnectedSession() {
    String disconnectedSessionId = "session-456";

    SessionDisconnectEvent event = createDisconnectEvent(disconnectedSessionId);

    when(userPresenceService.removeSession(disconnectedSessionId)).thenReturn(Optional.of(USER_ID));

    listener.handleDisconnect(event);

    verify(userPresenceService).removeSession(disconnectedSessionId);
    verify(presenceBroadcaster).publish(USER_ID, false);

    verify(userPresenceService, never()).removeSession(SESSION_ID);
  }
}
