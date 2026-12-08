package com.jeannimi.messenger.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.kafka.event.MessageSentEvent;
import com.jeannimi.messenger.adapter.out.kafka.KafkaMessageBroker;
import com.jeannimi.messenger.application.event.ApplicationEvent;
import com.jeannimi.messenger.application.event.ChatCreatedEvent;
import com.jeannimi.messenger.application.event.EventType;
import com.jeannimi.messenger.application.event.MessageCreatedEvent;
import com.jeannimi.messenger.application.event.MessageDeletedEvent;
import com.jeannimi.messenger.application.event.MessageReadEvent;
import com.jeannimi.messenger.application.event.service.ProcessedEventService;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import com.jeannimi.messenger.application.port.in.MessageNotificationUseCase;
import com.jeannimi.messenger.application.port.out.messaging.RealtimeEventPublisherPort;
import com.jeannimi.messenger.application.user.dto.UserResult;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
@SpringBootTest(
    properties = {
      "app.kafka.enabled=true",
      "app.kafka.outbox-publisher.enabled=false",
      "spring.kafka.listener.auto-startup=true",
      "file-storage.cleanup.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
class EventConsumerIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY =
      TestStorage.createFor(MessageOutboxIntegrationIT.class);

  private static final UUID MESSAGE_EVENT_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final UUID READ_EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

  private static final UUID DELETE_EVENT_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000003");

  private static final UUID CHAT_EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");

  private static final UUID CHAT_ID = UUID.fromString("00000000-0000-0000-0000-000000000005");

  private static final UUID SENDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000006");

  private static final UUID RECIPIENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000007");

  private static final UUID MESSAGE_ID = UUID.fromString("00000000-0000-0000-0000-000000000008");

  private static final UUID LAST_READ_MESSAGE_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000009");

  @Container
  private static final KafkaContainer KAFKA =
      new KafkaContainer(DockerImageName.parse("apache/kafka-native:3.8.0"));

  @Autowired private KafkaMessageBroker kafkaMessageBroker;

  @Autowired private ObjectMapper objectMapper;

  @Autowired private ProcessedEventService processedEventService;

  @MockitoBean private RealtimeEventPublisherPort realtimeEventPublisher;

  @MockitoBean private MessageNotificationUseCase messageNotificationUseCase;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_event_consumer_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
    registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(MessageOutboxIntegrationIT.class);
  }

  @Test
  void shouldPublishMessageCreatedEventAndRegisterItAsProcessed() throws Exception {
    EventId eventId = new EventId(MESSAGE_EVENT_ID);

    MessageSentEvent event = createMessageSentEvent();

    publishMessageEvent(eventId, event);

    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              assertThat(processedEventService.existsByEventId(eventId)).isTrue();

              ArgumentCaptor<ApplicationEvent> eventCaptor =
                  ArgumentCaptor.forClass(ApplicationEvent.class);

              verify(realtimeEventPublisher)
                  .publish(eq(EventType.MESSAGE_CREATED), eventCaptor.capture());

              assertThat(eventCaptor.getValue()).isInstanceOf(MessageCreatedEvent.class);

              MessageCreatedEvent publishedEvent = (MessageCreatedEvent) eventCaptor.getValue();

              assertThat(publishedEvent.message().id()).isEqualTo(new MessageId(MESSAGE_ID));

              assertThat(publishedEvent.message().content()).isEqualTo("Integration test message");

              assertThat(publishedEvent.recipientUserIds())
                  .containsExactly(new UserId(RECIPIENT_ID));
            });
  }

  @Test
  void shouldPublishMessageReadEventAndRegisterItAsProcessed() throws Exception {
    EventId eventId = new EventId(READ_EVENT_ID);

    MessageReadEvent event =
        new MessageReadEvent(
            new MessageId(MESSAGE_ID),
            new ChatId(CHAT_ID),
            new UserId(RECIPIENT_ID),
            new UserId(SENDER_ID),
            Instant.now(),
            new MessageId(LAST_READ_MESSAGE_ID));

    publishEvent("chat.read", eventId, EventType.MESSAGE_READ.name(), event);

    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              assertThat(processedEventService.existsByEventId(eventId)).isTrue();

              ArgumentCaptor<ApplicationEvent> eventCaptor =
                  ArgumentCaptor.forClass(ApplicationEvent.class);

              verify(realtimeEventPublisher)
                  .publish(eq(EventType.MESSAGE_READ), eventCaptor.capture());

              assertThat(eventCaptor.getValue()).isInstanceOf(MessageReadEvent.class);

              MessageReadEvent publishedEvent = (MessageReadEvent) eventCaptor.getValue();

              assertThat(publishedEvent.messageId()).isEqualTo(new MessageId(MESSAGE_ID));

              assertThat(publishedEvent.readerId()).isEqualTo(new UserId(RECIPIENT_ID));

              assertThat(publishedEvent.senderId()).isEqualTo(new UserId(SENDER_ID));
            });
  }

  @Test
  void shouldPublishMessageDeletedEventAndRegisterItAsProcessed() throws Exception {
    EventId eventId = new EventId(DELETE_EVENT_ID);

    MessageDeletedEvent event =
        new MessageDeletedEvent(
            new MessageId(MESSAGE_ID),
            new ChatId(CHAT_ID),
            new UserId(SENDER_ID),
            Instant.now(),
            List.of(new UserId(RECIPIENT_ID)));

    publishEvent("chat.delete", eventId, EventType.MESSAGE_DELETED.name(), event);

    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              assertThat(processedEventService.existsByEventId(eventId)).isTrue();

              ArgumentCaptor<ApplicationEvent> eventCaptor =
                  ArgumentCaptor.forClass(ApplicationEvent.class);

              verify(realtimeEventPublisher)
                  .publish(eq(EventType.MESSAGE_DELETED), eventCaptor.capture());

              assertThat(eventCaptor.getValue()).isInstanceOf(MessageDeletedEvent.class);

              MessageDeletedEvent publishedEvent = (MessageDeletedEvent) eventCaptor.getValue();

              assertThat(publishedEvent.messageId()).isEqualTo(new MessageId(MESSAGE_ID));

              assertThat(publishedEvent.deletedBy()).isEqualTo(new UserId(SENDER_ID));

              assertThat(publishedEvent.recipientUserIds())
                  .containsExactly(new UserId(RECIPIENT_ID));
            });
  }

  @Test
  void shouldPublishChatCreatedEventAndRegisterItAsProcessed() throws Exception {
    EventId eventId = new EventId(CHAT_EVENT_ID);

    ChatCreatedEvent event = createChatCreatedEvent();

    publishEvent("chat.events", eventId, EventType.CHAT_CREATED.name(), event);

    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              assertThat(processedEventService.existsByEventId(eventId)).isTrue();

              ArgumentCaptor<ApplicationEvent> eventCaptor =
                  ArgumentCaptor.forClass(ApplicationEvent.class);

              verify(realtimeEventPublisher)
                  .publish(eq(EventType.CHAT_CREATED), eventCaptor.capture());

              assertThat(eventCaptor.getValue()).isInstanceOf(ChatCreatedEvent.class);

              ChatCreatedEvent publishedEvent = (ChatCreatedEvent) eventCaptor.getValue();

              assertThat(publishedEvent.chatId()).isEqualTo(new ChatId(CHAT_ID));

              assertThat(publishedEvent.name()).isEqualTo("Integration test chat");

              assertThat(publishedEvent.memberIds())
                  .containsExactly(new UserId(SENDER_ID), new UserId(RECIPIENT_ID));
            });
  }

  @Test
  void shouldNotProcessSameChatEventTwice() throws Exception {
    EventId eventId = new EventId(CHAT_EVENT_ID);

    ChatCreatedEvent event = createChatCreatedEvent();

    publishEvent("chat.events", eventId, EventType.CHAT_CREATED.name(), event);

    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              assertThat(processedEventService.existsByEventId(eventId)).isTrue();

              verify(realtimeEventPublisher, times(1))
                  .publish(eq(EventType.CHAT_CREATED), any(ApplicationEvent.class));
            });

    // Повторная отправка с тем же eventId.
    publishEvent("chat.events", eventId, EventType.CHAT_CREATED.name(), event);

    // Отправляем контрольное событие в тот же топик и с тем же ключом.
    // Оно подтверждает, что consumer уже дошёл до повторного сообщения.
    UUID controlEventId = UUID.fromString("00000000-0000-0000-0000-000000000010");

    ChatCreatedEvent controlEvent =
        new ChatCreatedEvent(
            new ChatId(CHAT_ID),
            "Control chat",
            ChatType.GROUP,
            List.of(new UserId(SENDER_ID), new UserId(RECIPIENT_ID)));

    publishEvent(
        "chat.events", new EventId(controlEventId), EventType.CHAT_CREATED.name(), controlEvent);

    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              assertThat(processedEventService.existsByEventId(new EventId(controlEventId)))
                  .isTrue();

              verify(realtimeEventPublisher, times(2))
                  .publish(eq(EventType.CHAT_CREATED), any(ApplicationEvent.class));
            });
  }

  private MessageSentEvent createMessageSentEvent() {
    UserResult sender = new UserResult(new UserId(SENDER_ID), "sender1", "Sender", Role.USER);

    MessageResult message =
        new MessageResult(
            new MessageId(MESSAGE_ID),
            new ChatId(CHAT_ID),
            sender,
            "Integration test message",
            Instant.now(),
            null);

    return new MessageSentEvent(
        message.id(),
        message.chatId(),
        ChatType.PRIVATE,
        null,
        sender,
        message.content(),
        message.createdAt(),
        null,
        List.of(new UserId(RECIPIENT_ID)));
  }

  private ChatCreatedEvent createChatCreatedEvent() {
    return new ChatCreatedEvent(
        new ChatId(CHAT_ID),
        "Integration test chat",
        ChatType.GROUP,
        List.of(new UserId(SENDER_ID), new UserId(RECIPIENT_ID)));
  }

  private void publishMessageEvent(EventId eventId, MessageSentEvent event)
      throws JsonProcessingException {

    publishEvent("chat.messages", eventId, "MESSAGE_SENT", event);
  }

  private void publishEvent(String topic, EventId eventId, String eventType, Object event)
      throws JsonProcessingException {

    String payload = objectMapper.writeValueAsString(event);

    kafkaMessageBroker.publish(topic, eventId, new AggregateId(CHAT_ID), eventType, payload);
  }
}
