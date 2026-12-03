package com.jeannimi.messenger.adapter.in.kafka.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.application.event.ChatMemberLeftEvent;
import com.jeannimi.messenger.application.event.EventType;
import com.jeannimi.messenger.application.port.out.messaging.RealtimeEventPublisherPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatMemberLeftHandlerTest {

  @Mock private ObjectMapper objectMapper;

  @Mock private RealtimeEventPublisherPort realtimeEventPublisher;

  @Mock private JsonNode payload;

  @Mock private ChatMemberLeftEvent kafkaEvent;

  @InjectMocks private ChatMemberLeftHandler handler;

  @Test
  void shouldReturnChatMemberLeftEventType() {
    assertEquals(EventType.CHAT_MEMBER_LEFT, handler.supports());
  }

  @Test
  void shouldConvertPayloadAndPublishNewApplicationEvent() throws Exception {
    when(objectMapper.treeToValue(payload, ChatMemberLeftEvent.class)).thenReturn(kafkaEvent);

    handler.handle(payload);

    verify(objectMapper).treeToValue(payload, ChatMemberLeftEvent.class);

    ArgumentCaptor<ChatMemberLeftEvent> eventCaptor =
        ArgumentCaptor.forClass(ChatMemberLeftEvent.class);

    verify(realtimeEventPublisher)
        .publish(
            org.mockito.ArgumentMatchers.eq(EventType.CHAT_MEMBER_LEFT), eventCaptor.capture());

    ChatMemberLeftEvent applicationEvent = eventCaptor.getValue();

    assertNotSame(kafkaEvent, applicationEvent);
    assertEquals(kafkaEvent.chatId(), applicationEvent.chatId());
    assertEquals(kafkaEvent.userId(), applicationEvent.userId());
  }

  @Test
  void shouldThrowRuntimeExceptionWhenPayloadConversionFails() throws Exception {
    JsonProcessingException cause = new JsonProcessingException("Invalid payload") {};

    when(objectMapper.treeToValue(payload, ChatMemberLeftEvent.class)).thenThrow(cause);

    RuntimeException exception =
        assertThrows(RuntimeException.class, () -> handler.handle(payload));

    assertEquals("Failed to process CHAT_MEMBER_LEFT", exception.getMessage());
    assertEquals(cause, exception.getCause());

    verifyNoInteractions(realtimeEventPublisher);
  }

  @Test
  void shouldThrowRuntimeExceptionWhenPublishingFails() throws Exception {
    RuntimeException cause = new RuntimeException("Publishing failed");

    when(objectMapper.treeToValue(payload, ChatMemberLeftEvent.class)).thenReturn(kafkaEvent);

    doThrow(cause)
        .when(realtimeEventPublisher)
        .publish(
            org.mockito.ArgumentMatchers.eq(EventType.CHAT_MEMBER_LEFT),
            org.mockito.ArgumentMatchers.any(ChatMemberLeftEvent.class));

    RuntimeException exception =
        assertThrows(RuntimeException.class, () -> handler.handle(payload));

    assertEquals("Failed to process CHAT_MEMBER_LEFT", exception.getMessage());
    assertEquals(cause, exception.getCause());

    verify(objectMapper).treeToValue(payload, ChatMemberLeftEvent.class);
    verify(realtimeEventPublisher)
        .publish(
            org.mockito.ArgumentMatchers.eq(EventType.CHAT_MEMBER_LEFT),
            org.mockito.ArgumentMatchers.any(ChatMemberLeftEvent.class));
  }
}
