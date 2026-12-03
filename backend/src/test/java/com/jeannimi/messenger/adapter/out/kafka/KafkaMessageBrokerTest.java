package com.jeannimi.messenger.adapter.out.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class KafkaMessageBrokerTest {

  @Mock private KafkaTemplate<String, String> kafkaTemplate;

  @Mock private ObjectMapper objectMapper;

  @Mock private JsonNode payloadNode;

  private KafkaMessageBroker broker;

  private final UUID eventUuid = UUID.fromString("123e4567-e89b-42d3-a456-426614174001");

  private final UUID aggregateUuid = UUID.fromString("123e4567-e89b-42d3-a456-426614174002");

  private final EventId eventId = new EventId(eventUuid);

  private final AggregateId aggregateId = new AggregateId(aggregateUuid);

  private static final String TOPIC = "chat.messages";

  private static final String EVENT_TYPE = "MESSAGE_CREATED";

  private static final String PAYLOAD = "{\"messageId\":\"123\"}";

  private static final String SERIALIZED_MESSAGE = "{\"event\":\"message\"}";

  @BeforeEach
  void setUp() {
    broker = new KafkaMessageBroker(kafkaTemplate, objectMapper);
  }

  @Test
  void shouldPublishMessageSuccessfully() throws Exception {
    when(objectMapper.readTree(PAYLOAD)).thenReturn(payloadNode);

    when(objectMapper.writeValueAsString(any())).thenReturn(SERIALIZED_MESSAGE);

    when(kafkaTemplate.send(TOPIC, aggregateUuid.toString(), SERIALIZED_MESSAGE))
        .thenReturn(CompletableFuture.completedFuture(null));

    broker.publish(TOPIC, eventId, aggregateId, EVENT_TYPE, PAYLOAD);

    verify(objectMapper).readTree(PAYLOAD);
    verify(objectMapper).writeValueAsString(any());

    verify(kafkaTemplate).send(TOPIC, aggregateUuid.toString(), SERIALIZED_MESSAGE);
  }

  @Test
  void shouldThrowIllegalStateExceptionWhenReadingPayloadFails() throws Exception {
    JsonProcessingException cause = new JsonProcessingException("Invalid JSON") {};

    when(objectMapper.readTree(PAYLOAD)).thenThrow(cause);

    IllegalStateException exception =
        assertThrows(
            IllegalStateException.class,
            () -> broker.publish(TOPIC, eventId, aggregateId, EVENT_TYPE, PAYLOAD));

    assertEquals("Failed to serialize Kafka event", exception.getMessage());
    assertSame(cause, exception.getCause());

    verify(objectMapper).readTree(PAYLOAD);
    verify(objectMapper, never()).writeValueAsString(any());
    verify(kafkaTemplate, never()).send(any(String.class), any(String.class), any(String.class));
  }

  @Test
  void shouldThrowIllegalStateExceptionWhenEnvelopeSerializationFails() throws Exception {
    JsonProcessingException cause = new JsonProcessingException("Envelope serialization failed") {};

    when(objectMapper.readTree(PAYLOAD)).thenReturn(payloadNode);
    when(objectMapper.writeValueAsString(any())).thenThrow(cause);

    IllegalStateException exception =
        assertThrows(
            IllegalStateException.class,
            () -> broker.publish(TOPIC, eventId, aggregateId, EVENT_TYPE, PAYLOAD));

    assertEquals("Failed to serialize Kafka event", exception.getMessage());
    assertSame(cause, exception.getCause());

    verify(objectMapper).readTree(PAYLOAD);
    verify(objectMapper).writeValueAsString(any());
    verify(kafkaTemplate, never()).send(any(String.class), any(String.class), any(String.class));
  }

  @Test
  void shouldThrowIllegalStateExceptionWhenKafkaPublishingFails() throws Exception {
    RuntimeException cause = new RuntimeException("Kafka unavailable");

    when(objectMapper.readTree(PAYLOAD)).thenReturn(payloadNode);
    when(objectMapper.writeValueAsString(any())).thenReturn(SERIALIZED_MESSAGE);

    CompletableFuture<SendResult<String, String>> failedFuture = new CompletableFuture<>();

    failedFuture.completeExceptionally(cause);

    when(kafkaTemplate.send(TOPIC, aggregateUuid.toString(), SERIALIZED_MESSAGE))
        .thenReturn(failedFuture);

    IllegalStateException exception =
        assertThrows(
            IllegalStateException.class,
            () -> broker.publish(TOPIC, eventId, aggregateId, EVENT_TYPE, PAYLOAD));

    assertEquals("Failed to publish message to Kafka", exception.getMessage());

    assertEquals(ExecutionException.class, exception.getCause().getClass());
    assertSame(cause, exception.getCause().getCause());

    verify(objectMapper).readTree(PAYLOAD);
    verify(objectMapper).writeValueAsString(any());

    verify(kafkaTemplate).send(TOPIC, aggregateUuid.toString(), SERIALIZED_MESSAGE);
  }
}
