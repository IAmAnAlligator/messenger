package com.jeannimi.messenger.adapter.in.websocket.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.in.security.websocket.WsUserPrincipal;
import com.jeannimi.messenger.adapter.in.websocket.dto.PresenceUpdateRequest;
import com.jeannimi.messenger.application.chat.service.ChatService;
import com.jeannimi.messenger.application.presence.service.UserPresenceService;
import com.jeannimi.messenger.domain.user.UserId;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

class PresenceControllerTest {

  private UserPresenceService userPresenceService;
  private ChatService chatService;

  private PresenceController controller;

  private static final String SESSION_ID = "test-session";

  private static final UserId USER_ID = new UserId(UUID.randomUUID());

  private static final String CHAT_ID = UUID.randomUUID().toString();

  @BeforeEach
  void setUp() {
    userPresenceService = mock(UserPresenceService.class);
    chatService = mock(ChatService.class);

    controller = new PresenceController(userPresenceService, chatService);
  }

  @Test
  void shouldThrowWhenPrincipalIsNotAuthentication() {
    Principal principal = () -> "anonymous";

    assertThatThrownBy(
            () ->
                controller.updatePresence(
                    new PresenceUpdateRequest(CHAT_ID, true), principal, SESSION_ID))
        .isInstanceOf(AuthenticationCredentialsNotFoundException.class)
        .hasMessage("WebSocket authentication is required");
  }

  @Test
  void shouldThrowWhenAuthenticationPrincipalIsInvalid() {
    Authentication authentication = mock(Authentication.class);

    when(authentication.getPrincipal()).thenReturn("invalid-principal");

    assertThatThrownBy(
            () ->
                controller.updatePresence(
                    new PresenceUpdateRequest(CHAT_ID, true), authentication, SESSION_ID))
        .isInstanceOf(AuthenticationCredentialsNotFoundException.class)
        .hasMessage("Invalid WebSocket principal");
  }

  @Test
  void shouldThrowWhenSessionIdIsNull() {
    assertThatThrownBy(
            () ->
                controller.updatePresence(
                    new PresenceUpdateRequest(CHAT_ID, true), authenticatedPrincipal(), null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("WebSocket session ID is required");
  }

  @Test
  void shouldThrowWhenSessionIdIsBlank() {
    assertThatThrownBy(
            () ->
                controller.updatePresence(
                    new PresenceUpdateRequest(CHAT_ID, true), authenticatedPrincipal(), " "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("WebSocket session ID is required");
  }

  @Test
  void shouldThrowWhenPresenceUpdateIsNull() {
    assertThatThrownBy(() -> controller.updatePresence(null, authenticatedPrincipal(), SESSION_ID))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Presence update is required");
  }

  @Test
  void shouldThrowWhenVisibleChatIdIsNull() {
    assertThatThrownBy(
            () ->
                controller.updatePresence(
                    new PresenceUpdateRequest(null, true), authenticatedPrincipal(), SESSION_ID))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Chat ID is required when the chat is visible");
  }

  @Test
  void shouldThrowWhenVisibleChatIdIsBlank() {
    assertThatThrownBy(
            () ->
                controller.updatePresence(
                    new PresenceUpdateRequest(" ", true), authenticatedPrincipal(), SESSION_ID))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Chat ID is required when the chat is visible");
  }

  @Test
  void shouldThrowWhenVisibleChatIdIsInvalid() {
    assertThatThrownBy(
            () ->
                controller.updatePresence(
                    new PresenceUpdateRequest("invalid-uuid", true),
                    authenticatedPrincipal(),
                    SESSION_ID))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Invalid chat ID")
        .hasCauseInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldThrowWhenUserIsNotChatParticipant() {
    when(chatService.isParticipant(
            org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(USER_ID)))
        .thenReturn(false);

    assertThatThrownBy(
            () ->
                controller.updatePresence(
                    new PresenceUpdateRequest(CHAT_ID, true), authenticatedPrincipal(), SESSION_ID))
        .isInstanceOf(AuthenticationCredentialsNotFoundException.class)
        .hasMessage("User is not a participant of the requested chat");
  }

  private Authentication authenticatedPrincipal() {
    return new UsernamePasswordAuthenticationToken(new WsUserPrincipal(USER_ID), null, List.of());
  }
}
