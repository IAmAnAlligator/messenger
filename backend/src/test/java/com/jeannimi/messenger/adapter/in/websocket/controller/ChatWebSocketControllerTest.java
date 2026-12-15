package com.jeannimi.messenger.adapter.in.websocket.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.in.security.websocket.WsUserPrincipal;
import com.jeannimi.messenger.application.chat.service.ChatService;
import com.jeannimi.messenger.application.exception.ForbiddenException;
import com.jeannimi.messenger.application.message.service.MessageService;
import com.jeannimi.messenger.application.presence.service.UserPresenceService;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

class ChatWebSocketControllerTest {

  private MessageService messageService;
  private ChatService chatService;
  private UserPresenceService userPresenceService;

  private ChatWebSocketController controller;

  private static final UserId USER_ID = new UserId(UUID.randomUUID());

  private static final UserId TARGET_USER_ID = new UserId(UUID.randomUUID());

  @BeforeEach
  void setUp() {
    messageService = mock(MessageService.class);
    chatService = mock(ChatService.class);
    userPresenceService = mock(UserPresenceService.class);

    controller = new ChatWebSocketController(messageService, chatService, userPresenceService);
  }

  @Test
  void shouldThrowWhenAuthenticationIsNull() {
    assertThatThrownBy(() -> controller.getPresence(TARGET_USER_ID.value(), null))
        .isInstanceOf(ForbiddenException.class)
        .hasMessage("Unauthorized WebSocket request");
  }

  @Test
  void shouldThrowWhenAuthenticationPrincipalIsInvalid() {
    Authentication authentication = mock(Authentication.class);

    when(authentication.getPrincipal()).thenReturn("invalid-principal");

    assertThatThrownBy(() -> controller.getPresence(TARGET_USER_ID.value(), authentication))
        .isInstanceOf(ForbiddenException.class)
        .hasMessage("Unauthorized WebSocket request");
  }

  @Test
  void shouldThrowWhenRequestingOwnPresence() {
    Authentication authentication = authenticatedPrincipal(USER_ID);

    assertThatThrownBy(() -> controller.getPresence(USER_ID.value(), authentication))
        .isInstanceOf(ForbiddenException.class)
        .hasMessage("Cannot request your own presence");
  }

  @Test
  void shouldThrowWhenPrivateChatDoesNotExist() {
    Authentication authentication = authenticatedPrincipal(USER_ID);

    when(chatService.findPrivateChat(USER_ID, TARGET_USER_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> controller.getPresence(TARGET_USER_ID.value(), authentication))
        .isInstanceOf(ForbiddenException.class)
        .hasMessage("Access denied");
  }

  private Authentication authenticatedPrincipal(UserId userId) {
    Authentication authentication = mock(Authentication.class);

    when(authentication.getPrincipal()).thenReturn(new WsUserPrincipal(userId));

    return authentication;
  }
}
