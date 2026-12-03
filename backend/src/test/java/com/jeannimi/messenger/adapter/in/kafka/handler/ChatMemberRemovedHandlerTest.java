package com.jeannimi.messenger.adapter.in.kafka.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.application.event.ChatMemberRemovedEvent;
import com.jeannimi.messenger.application.event.EventType;
import com.jeannimi.messenger.application.port.out.messaging.RealtimeEventPublisherPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatMemberRemovedHandlerTest {

  @Mock private ObjectMapper objectMapper;

  @Mock private RealtimeEventPublisherPort realtimeEventPublisher;

  @Mock private JsonNode payload;

  @Mock private ChatMemberRemovedEvent event;

  @InjectMocks private ChatMemberRemovedHandler handler;

  @Test
  void shouldReturnChatMemberRemovedEventType() {
    assertEquals(EventType.CHAT_MEMBER_REMOVED, handler.supports());
  }

  @Test
  void shouldConvertPayloadAndPublishEvent() throws Exception {
    when(objectMapper.treeToValue(payload, ChatMemberRemovedEvent.class)).thenReturn(event);

    handler.handle(payload);

    verify(objectMapper).treeToValue(payload, ChatMemberRemovedEvent.class);
    verify(realtimeEventPublisher).publish(EventType.CHAT_MEMBER_REMOVED, event);
  }

  @Test
  void shouldThrowRuntimeExceptionWhenPayloadConversionFails() throws Exception {
    JsonProcessingException cause = new JsonProcessingException("Invalid payload") {};

    when(objectMapper.treeToValue(payload, ChatMemberRemovedEvent.class)).thenThrow(cause);

    RuntimeException exception =
        assertThrows(RuntimeException.class, () -> handler.handle(payload));

    assertEquals("Failed to process CHAT_MEMBER_REMOVED", exception.getMessage());
    assertEquals(cause, exception.getCause());

    verifyNoInteractions(realtimeEventPublisher);
  }

  @Test
  void shouldThrowRuntimeExceptionWhenPublishingFails() throws Exception {
    RuntimeException cause = new RuntimeException("Publishing failed");

    when(objectMapper.treeToValue(payload, ChatMemberRemovedEvent.class)).thenReturn(event);

    doThrow(cause).when(realtimeEventPublisher).publish(EventType.CHAT_MEMBER_REMOVED, event);

    RuntimeException exception =
        assertThrows(RuntimeException.class, () -> handler.handle(payload));

    assertEquals("Failed to process CHAT_MEMBER_REMOVED", exception.getMessage());
    assertEquals(cause, exception.getCause());

    verify(objectMapper).treeToValue(payload, ChatMemberRemovedEvent.class);
    verify(realtimeEventPublisher).publish(EventType.CHAT_MEMBER_REMOVED, event);
  }
}
