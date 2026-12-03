package com.jeannimi.messenger.adapter.out.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.adapter.kafka.event.MessageSentEvent;
import com.jeannimi.messenger.adapter.out.kafka.mapper.KafkaEventMapper;
import com.jeannimi.messenger.adapter.out.kafka.mapper.KafkaTopicMapper;
import com.jeannimi.messenger.application.event.ApplicationEvent;
import com.jeannimi.messenger.application.event.EventType;
import com.jeannimi.messenger.application.event.MessageCreatedEvent;
import com.jeannimi.messenger.application.outbox.service.OutboxService;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EventPublisherAdapterTest {

  @Mock private OutboxService outboxService;

  @Mock private ObjectMapper objectMapper;

  @Mock private KafkaEventMapper kafkaEventMapper;

  @Mock private KafkaTopicMapper kafkaTopicMapper;

  @Mock private AggregateId aggregateId;

  @Mock private MessageCreatedEvent messageCreatedEvent;

  @Mock private ApplicationEvent applicationEvent;

  @Mock private JsonNode payload;

  @Mock private MessageSentEvent kafkaEvent;

  private EventPublisherAdapter adapter;

  @BeforeEach
  void setUp() {
    adapter =
        new EventPublisherAdapter(outboxService, objectMapper, kafkaEventMapper, kafkaTopicMapper);
  }

  @Test
  void shouldPublishMessageCreatedEvent() throws Exception {
    String topic = "chat.messages";
    String serializedPayload = "{\"messageId\":\"123\"}";

    when(kafkaEventMapper.toKafkaEvent(messageCreatedEvent)).thenReturn(kafkaEvent);

    when(objectMapper.valueToTree(any())).thenReturn(payload);
    when(objectMapper.writeValueAsString(payload)).thenReturn(serializedPayload);
    when(kafkaTopicMapper.toTopic(EventType.MESSAGE_CREATED)).thenReturn(topic);

    adapter.publish(EventType.MESSAGE_CREATED, aggregateId, messageCreatedEvent);

    verify(kafkaEventMapper).toKafkaEvent(messageCreatedEvent);
    verify(objectMapper).valueToTree(any());
    verify(objectMapper).writeValueAsString(payload);

    verify(outboxService)
        .saveEvent(topic, EventType.MESSAGE_CREATED.name(), aggregateId, serializedPayload);
  }

  @Test
  void shouldPublishNonMessageCreatedEvent() throws Exception {
    EventType type = EventType.CHAT_CREATED;
    String topic = "chat.events";
    String serializedPayload = "{\"chatId\":\"123\"}";

    when(objectMapper.valueToTree(applicationEvent)).thenReturn(payload);
    when(objectMapper.writeValueAsString(payload)).thenReturn(serializedPayload);
    when(kafkaTopicMapper.toTopic(type)).thenReturn(topic);

    adapter.publish(type, aggregateId, applicationEvent);

    verify(objectMapper).valueToTree(applicationEvent);
    verify(objectMapper).writeValueAsString(payload);

    verifyNoInteractions(kafkaEventMapper);

    verify(outboxService).saveEvent(topic, type.name(), aggregateId, serializedPayload);
  }

  @Test
  void shouldThrowOutboxExceptionWhenSerializationFails() throws Exception {
    JsonProcessingException cause = new JsonProcessingException("Serialization failed") {};

    when(objectMapper.valueToTree(applicationEvent)).thenReturn(payload);
    when(objectMapper.writeValueAsString(payload)).thenThrow(cause);

    OutboxException exception =
        assertThrows(
            OutboxException.class,
            () -> adapter.publish(EventType.CHAT_CREATED, aggregateId, applicationEvent));

    assertEquals("Failed to serialize event", exception.getMessage());
    assertSame(cause, exception.getCause());

    verify(outboxService, never()).saveEvent(any(), any(), any(), any());
  }

  @Test
  void shouldNotSaveEventWhenSerializationFails() throws Exception {
    JsonProcessingException cause = new JsonProcessingException("Invalid JSON") {};

    when(objectMapper.valueToTree(applicationEvent)).thenReturn(payload);
    when(objectMapper.writeValueAsString(payload)).thenThrow(cause);

    assertThrows(
        OutboxException.class,
        () -> adapter.publish(EventType.CHAT_CREATED, aggregateId, applicationEvent));

    verify(kafkaTopicMapper).toTopic(EventType.CHAT_CREATED);
    verify(outboxService, never()).saveEvent(any(), any(), any(), any());
  }
}
