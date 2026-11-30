package com.jeannimi.messenger.adapter.in.kafka.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.adapter.in.kafka.exception.InvalidKafkaEventException;
import com.jeannimi.messenger.adapter.in.kafka.handler.ChatEventHandler;
import com.jeannimi.messenger.adapter.in.kafka.mapper.KafkaEventToApplicationEventMapper;
import com.jeannimi.messenger.adapter.kafka.envelope.KafkaEventEnvelope;
import com.jeannimi.messenger.adapter.kafka.event.MessageSentEvent;
import com.jeannimi.messenger.adapter.out.kafka.KafkaTopics;
import com.jeannimi.messenger.application.event.EventType;
import com.jeannimi.messenger.application.event.MessageCreatedEvent;
import com.jeannimi.messenger.application.event.MessageDeletedEvent;
import com.jeannimi.messenger.application.event.MessageReadEvent;
import com.jeannimi.messenger.application.event.service.ProcessedEventService;
import com.jeannimi.messenger.application.port.out.messaging.RealtimeEventPublisherPort;
import com.jeannimi.messenger.domain.common.EventId;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class EventConsumer {

  private final ObjectMapper objectMapper;
  private final KafkaEventToApplicationEventMapper eventMapper;
  private final RealtimeEventPublisherPort realtimeEventPublisher;
  private final ProcessedEventService processedEventService;
  private final List<ChatEventHandler> handlers;

  private Map<EventType, ChatEventHandler> handlerMap;

  @PostConstruct
  private void init() {
    handlerMap =
        handlers.stream()
            .collect(Collectors.toMap(ChatEventHandler::supports, Function.identity()));
  }

  // =========================
  // CHAT MESSAGES
  // =========================

  @KafkaListener(
      topics = KafkaTopics.CHAT_MESSAGES,
      groupId = "chat-ws-group",
      containerFactory = "chatMessagesKafkaListenerContainerFactory")
  public void consumeMessage(String payload, Acknowledgment ack) {

    process(
        payload,
        ack,
        MessageSentEvent.class,
        event -> {
          MessageCreatedEvent applicationEvent = eventMapper.toApplicationEvent(event);

          realtimeEventPublisher.publish(EventType.MESSAGE_CREATED, applicationEvent);
        });
  }

  // =========================
  // READ EVENTS
  // =========================

  @KafkaListener(
      topics = KafkaTopics.CHAT_READ,
      groupId = "chat-ws-group",
      containerFactory = "chatReadKafkaListenerContainerFactory")
  public void consumeRead(String payload, Acknowledgment ack) {

    process(
        payload,
        ack,
        MessageReadEvent.class,
        event -> realtimeEventPublisher.publish(EventType.MESSAGE_READ, event));
  }

  // =========================
  // MESSAGE DELETE
  // =========================

  @KafkaListener(
      topics = KafkaTopics.CHAT_MESSAGE_DELETED,
      groupId = "chat-ws-group",
      containerFactory = "chatMessagesKafkaListenerContainerFactory")
  public void consumeDelete(String payload, Acknowledgment ack) {

    process(
        payload,
        ack,
        MessageDeletedEvent.class,
        event -> realtimeEventPublisher.publish(EventType.MESSAGE_DELETED, event));
  }

  // =========================
  // CHAT EVENTS
  // =========================

  @KafkaListener(
      topics = KafkaTopics.CHAT_EVENTS,
      groupId = "chat-ws-group",
      containerFactory = "chatEventsKafkaListenerContainerFactory")
  public void consumeChatEvents(String payload, Acknowledgment ack) {

    processEnvelope(
        payload,
        ack,
        envelope -> {
          EventType eventType = parseEventType(envelope.eventType());

          ChatEventHandler handler = handlerMap.get(eventType);

          if (handler == null) {
            throw new InvalidKafkaEventException("No handler found for event type: " + eventType);
          }

          handler.handle(envelope.payload());
        });
  }

  // =========================
  // COMMON PROCESSOR
  // =========================

  private void processEnvelope(
      String payload, Acknowledgment ack, Consumer<KafkaEventEnvelope> consumer) {

    KafkaEventEnvelope envelope = deserializeEnvelope(payload);

    UUID eventIdValue = envelope.eventId();

    if (eventIdValue == null) {
      throw new InvalidKafkaEventException("Kafka eventId must not be null");
    }

    EventId eventId = new EventId(eventIdValue);

    if (processedEventService.existsByEventId(eventId)) {
      log.debug("Skipping already processed event: eventId={}", eventId);

      ack.acknowledge();
      return;
    }

    // Process the event first.
    consumer.accept(envelope);

    // Register only after successful processing.
    processedEventService.register(eventId);

    // Acknowledge only after processing and registration.
    ack.acknowledge();
  }

  private <T> void process(
      String payload, Acknowledgment ack, Class<T> type, EventHandler<T> handler) {

    processEnvelope(
        payload,
        ack,
        envelope -> {
          T event = deserializeEvent(envelope, type);

          handler.handle(event);
        });
  }

  // =========================
  // DESERIALIZATION
  // =========================

  private KafkaEventEnvelope deserializeEnvelope(String payload) {

    if (payload == null || payload.isBlank()) {
      throw new InvalidKafkaEventException("Kafka event payload must not be empty");
    }

    try {
      KafkaEventEnvelope envelope = objectMapper.readValue(payload, KafkaEventEnvelope.class);

      if (envelope == null) {
        throw new InvalidKafkaEventException("Kafka event envelope must not be null");
      }

      if (envelope.payload() == null || envelope.payload().isNull()) {
        throw new InvalidKafkaEventException("Kafka event payload must not be null");
      }

      return envelope;

    } catch (JsonProcessingException e) {
      throw new InvalidKafkaEventException("Failed to deserialize Kafka event envelope", e);
    }
  }

  private <T> T deserializeEvent(KafkaEventEnvelope envelope, Class<T> type) {

    try {
      T event = objectMapper.treeToValue(envelope.payload(), type);

      if (event == null) {
        throw new InvalidKafkaEventException("Kafka event must not be null");
      }

      return event;

    } catch (JsonProcessingException e) {
      throw new InvalidKafkaEventException("Failed to deserialize Kafka event", e);
    }
  }

  private EventType parseEventType(String rawEventType) {

    if (rawEventType == null || rawEventType.isBlank()) {
      throw new InvalidKafkaEventException("Kafka event type must not be empty");
    }

    try {
      return EventType.valueOf(rawEventType);
    } catch (IllegalArgumentException e) {
      throw new InvalidKafkaEventException("Unknown Kafka event type: " + rawEventType, e);
    }
  }

  @FunctionalInterface
  private interface EventHandler<T> {

    void handle(T event);
  }
}
