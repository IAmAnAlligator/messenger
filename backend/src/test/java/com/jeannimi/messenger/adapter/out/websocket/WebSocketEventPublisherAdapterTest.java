package com.jeannimi.messenger.adapter.out.websocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.websocket.dto.ChatCreatedWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.ChatDeletedWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.ChatMemberAddedWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.ChatMemberLeftWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.ChatMemberRemovedWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.ChatRenamedWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.MessageCreatedWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.MessageDeletedWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.MessageReadWebSocketDto;
import com.jeannimi.messenger.adapter.out.websocket.dto.WebSocketEvent;
import com.jeannimi.messenger.application.event.ApplicationEvent;
import com.jeannimi.messenger.application.event.ChatCreatedEvent;
import com.jeannimi.messenger.application.event.ChatDeletedEvent;
import com.jeannimi.messenger.application.event.ChatMemberAddedEvent;
import com.jeannimi.messenger.application.event.ChatMemberLeftEvent;
import com.jeannimi.messenger.application.event.ChatMemberRemovedEvent;
import com.jeannimi.messenger.application.event.ChatRenamedEvent;
import com.jeannimi.messenger.application.event.EventType;
import com.jeannimi.messenger.application.event.MessageCreatedEvent;
import com.jeannimi.messenger.application.event.MessageDeletedEvent;
import com.jeannimi.messenger.application.event.MessageReadEvent;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class WebSocketEventPublisherAdapterTest {

  @Mock private SimpMessagingTemplate messagingTemplate;

  private WebSocketEventPublisherAdapter adapter;

  private ChatId chatId;
  private UserId userId;
  private UserId secondUserId;

  @BeforeEach
  void setUp() {
    adapter = new WebSocketEventPublisherAdapter(messagingTemplate);

    chatId = new ChatId(UUID.randomUUID());
    userId = new UserId(UUID.randomUUID());
    secondUserId = new UserId(UUID.randomUUID());
  }

  @Test
  void shouldPublishMessageCreatedEvent() {
    MessageCreatedEvent event = mock(MessageCreatedEvent.class, RETURNS_DEEP_STUBS);

    when(event.message().chatId()).thenReturn(chatId);
    when(event.recipientUserIds()).thenReturn(List.of(userId, secondUserId));

    MessageCreatedWebSocketDto payload = mock(MessageCreatedWebSocketDto.class);

    try (MockedStatic<MessageCreatedWebSocketDto> dtoFactory =
        mockStatic(MessageCreatedWebSocketDto.class)) {

      dtoFactory.when(() -> MessageCreatedWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.MESSAGE_CREATED, event);

      verify(messagingTemplate)
          .convertAndSend(eq("/topic/chat/" + chatId.value()), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(secondUserId)), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldPublishMessageReadEvent() {
    MessageReadEvent event = mock(MessageReadEvent.class);

    when(event.chatId()).thenReturn(chatId);
    when(event.senderId()).thenReturn(userId);

    MessageReadWebSocketDto payload = mock(MessageReadWebSocketDto.class);

    try (MockedStatic<MessageReadWebSocketDto> dtoFactory =
        mockStatic(MessageReadWebSocketDto.class)) {

      dtoFactory.when(() -> MessageReadWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.MESSAGE_READ, event);

      verify(messagingTemplate)
          .convertAndSend(eq("/topic/chat/" + chatId.value()), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldPublishMessageDeletedEvent() {
    MessageDeletedEvent event = mock(MessageDeletedEvent.class);

    when(event.chatId()).thenReturn(chatId);
    when(event.recipientUserIds()).thenReturn(List.of(userId, secondUserId));

    MessageDeletedWebSocketDto payload = mock(MessageDeletedWebSocketDto.class);

    try (MockedStatic<MessageDeletedWebSocketDto> dtoFactory =
        mockStatic(MessageDeletedWebSocketDto.class)) {

      dtoFactory.when(() -> MessageDeletedWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.MESSAGE_DELETED, event);

      verify(messagingTemplate)
          .convertAndSend(eq("/topic/chat/" + chatId.value()), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(secondUserId)), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldPublishChatCreatedEvent() {
    ChatCreatedEvent event = mock(ChatCreatedEvent.class);

    when(event.memberIds()).thenReturn(List.of(userId, secondUserId));

    ChatCreatedWebSocketDto payload = mock(ChatCreatedWebSocketDto.class);

    try (MockedStatic<ChatCreatedWebSocketDto> dtoFactory =
        mockStatic(ChatCreatedWebSocketDto.class)) {

      dtoFactory.when(() -> ChatCreatedWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.CHAT_CREATED, event);

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(secondUserId)), any(WebSocketEvent.class));

      verify(messagingTemplate, times(2)).convertAndSend(anyString(), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldPublishChatDeletedEvent() {
    ChatDeletedEvent event = mock(ChatDeletedEvent.class);

    when(event.chatId()).thenReturn(chatId);
    when(event.recipientUserIds()).thenReturn(List.of(userId, secondUserId));

    ChatDeletedWebSocketDto payload = mock(ChatDeletedWebSocketDto.class);

    try (MockedStatic<ChatDeletedWebSocketDto> dtoFactory =
        mockStatic(ChatDeletedWebSocketDto.class)) {

      dtoFactory.when(() -> ChatDeletedWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.CHAT_DELETED, event);

      verify(messagingTemplate)
          .convertAndSend(eq("/topic/chat/" + chatId.value()), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(secondUserId)), any(WebSocketEvent.class));

      verify(messagingTemplate, times(3)).convertAndSend(anyString(), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldPublishChatMemberAddedEvent() {
    ChatMemberAddedEvent event = mock(ChatMemberAddedEvent.class);

    when(event.chatId()).thenReturn(chatId);
    when(event.userId()).thenReturn(userId);

    ChatMemberAddedWebSocketDto payload = mock(ChatMemberAddedWebSocketDto.class);

    try (MockedStatic<ChatMemberAddedWebSocketDto> dtoFactory =
        mockStatic(ChatMemberAddedWebSocketDto.class)) {

      dtoFactory.when(() -> ChatMemberAddedWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.CHAT_MEMBER_ADDED, event);

      verify(messagingTemplate)
          .convertAndSend(eq("/topic/chat/" + chatId.value()), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldPublishChatMemberRemovedEvent() {
    ChatMemberRemovedEvent event = mock(ChatMemberRemovedEvent.class);

    when(event.chatId()).thenReturn(chatId);
    when(event.userId()).thenReturn(userId);

    ChatMemberRemovedWebSocketDto payload = mock(ChatMemberRemovedWebSocketDto.class);

    try (MockedStatic<ChatMemberRemovedWebSocketDto> dtoFactory =
        mockStatic(ChatMemberRemovedWebSocketDto.class)) {

      dtoFactory.when(() -> ChatMemberRemovedWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.CHAT_MEMBER_REMOVED, event);

      verify(messagingTemplate)
          .convertAndSend(eq("/topic/chat/" + chatId.value()), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldPublishChatMemberLeftEvent() {
    ChatMemberLeftEvent event = mock(ChatMemberLeftEvent.class);

    when(event.chatId()).thenReturn(chatId);
    when(event.userId()).thenReturn(userId);

    ChatMemberLeftWebSocketDto payload = mock(ChatMemberLeftWebSocketDto.class);

    try (MockedStatic<ChatMemberLeftWebSocketDto> dtoFactory =
        mockStatic(ChatMemberLeftWebSocketDto.class)) {

      dtoFactory.when(() -> ChatMemberLeftWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.CHAT_MEMBER_LEFT, event);

      verify(messagingTemplate)
          .convertAndSend(eq("/topic/chat/" + chatId.value()), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldPublishChatRenamedEvent() {
    ChatRenamedEvent event = mock(ChatRenamedEvent.class);

    when(event.chatId()).thenReturn(chatId);
    when(event.recipientUserIds()).thenReturn(List.of(userId, secondUserId));

    ChatRenamedWebSocketDto payload = mock(ChatRenamedWebSocketDto.class);

    try (MockedStatic<ChatRenamedWebSocketDto> dtoFactory =
        mockStatic(ChatRenamedWebSocketDto.class)) {

      dtoFactory.when(() -> ChatRenamedWebSocketDto.from(event)).thenReturn(payload);

      adapter.publish(EventType.CHAT_RENAMED, event);

      verify(messagingTemplate)
          .convertAndSend(eq("/topic/chat/" + chatId.value()), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(userId)), any(WebSocketEvent.class));

      verify(messagingTemplate)
          .convertAndSend(eq(userDestination(secondUserId)), any(WebSocketEvent.class));
    }
  }

  @Test
  void shouldThrowExceptionWhenEventTypeIsUnsupported() {
    EventType eventType = EventType.FILE_DELETION_REQUESTED;

    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () -> adapter.publish(eventType, mock(ApplicationEvent.class)));

    assertEquals("Unsupported realtime event: " + eventType, exception.getMessage());

    verifyNoInteractions(messagingTemplate);
  }

  private String userDestination(UserId id) {
    return "/topic/user/" + id.value() + "/chats";
  }
}
