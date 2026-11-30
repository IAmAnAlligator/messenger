package com.jeannimi.messenger.adapter.in.kafka.consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.adapter.in.kafka.exception.InvalidKafkaEventException;
import com.jeannimi.messenger.adapter.in.kafka.mapper.KafkaEventToApplicationEventMapper;
import com.jeannimi.messenger.adapter.kafka.envelope.KafkaEventEnvelope;
import com.jeannimi.messenger.adapter.kafka.event.MessageSentEvent;
import com.jeannimi.messenger.application.event.MessageCreatedEvent;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import com.jeannimi.messenger.application.notification.dto.MessageNotification;
import com.jeannimi.messenger.application.port.in.MessageNotificationUseCase;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

@ExtendWith(MockitoExtension.class)
class NotificationConsumerTest {

  private static final String PAYLOAD = "{\"event\":\"test\"}";

  private static final UUID EVENT_UUID = UUID.fromString("018f1234-5678-7abc-8def-123456789001");

  private static final UUID MESSAGE_UUID = UUID.fromString("018f1234-5678-7abc-8def-123456789002");

  private static final UUID CHAT_UUID = UUID.fromString("018f1234-5678-7abc-8def-123456789003");

  private static final UUID SENDER_UUID = UUID.fromString("018f1234-5678-7abc-8def-123456789004");

  private static final UUID RECIPIENT_UUID =
      UUID.fromString("018f1234-5678-7abc-8def-123456789005");

  private static final EventId EVENT_ID = new EventId(EVENT_UUID);

  private static final MessageId MESSAGE_ID = new MessageId(MESSAGE_UUID);

  private static final ChatId CHAT_ID = new ChatId(CHAT_UUID);

  private static final UserId SENDER_ID = new UserId(SENDER_UUID);

  private static final UserId RECIPIENT_ID = new UserId(RECIPIENT_UUID);

  @Mock private ObjectMapper objectMapper;

  @Mock private KafkaEventToApplicationEventMapper eventMapper;

  @Mock private MessageNotificationUseCase messageNotificationUseCase;

  @Mock private Acknowledgment acknowledgment;

  @Mock private KafkaEventEnvelope envelope;

  @Mock private JsonNode payloadNode;

  @Mock private MessageSentEvent messageSentEvent;

  @Mock private MessageCreatedEvent applicationEvent;

  @Mock(answer = Answers.RETURNS_DEEP_STUBS)
  private MessageResult messageResult;

  private NotificationConsumer consumer;

  @BeforeEach
  void setUp() {
    consumer = new NotificationConsumer(objectMapper, eventMapper, messageNotificationUseCase);
  }

  // --------------------------------------------------
  // MESSAGE CREATED
  // --------------------------------------------------

  @Test
  void consumeMessage_shouldNotifyRecipientsAndAcknowledge() throws Exception {

    prepareValidEvent();

    when(applicationEvent.recipientUserIds()).thenReturn(List.of(SENDER_ID, RECIPIENT_ID));

    consumer.consumeMessage(PAYLOAD, acknowledgment);

    ArgumentCaptor<MessageNotification> captor = ArgumentCaptor.forClass(MessageNotification.class);

    InOrder inOrder = inOrder(eventMapper, messageNotificationUseCase, acknowledgment);

    inOrder.verify(eventMapper).toApplicationEvent(messageSentEvent);

    inOrder.verify(messageNotificationUseCase).notifyMessageReceived(captor.capture());

    inOrder.verify(acknowledgment).acknowledge();

    MessageNotification notification = captor.getValue();

    assertEquals(EVENT_ID, notification.eventId());
    assertEquals(MESSAGE_ID, notification.messageId());
    assertEquals(CHAT_ID, notification.chatId());
    assertEquals(ChatType.PRIVATE, notification.chatType());
    assertEquals("Test chat", notification.chatName());
    assertEquals(SENDER_ID, notification.senderId());
    assertEquals("sender", notification.senderUsername());
    assertEquals(List.of(RECIPIENT_ID), notification.recipientUserIds());
  }

  @Test
  void consumeMessage_shouldFilterNullRecipientsAndSender() throws Exception {

    prepareValidEvent();

    when(applicationEvent.recipientUserIds())
        .thenReturn(Arrays.asList(null, SENDER_ID, RECIPIENT_ID, null));

    consumer.consumeMessage(PAYLOAD, acknowledgment);

    ArgumentCaptor<MessageNotification> captor = ArgumentCaptor.forClass(MessageNotification.class);

    verify(messageNotificationUseCase).notifyMessageReceived(captor.capture());

    assertEquals(List.of(RECIPIENT_ID), captor.getValue().recipientUserIds());

    verify(acknowledgment).acknowledge();
  }

  @Test
  void consumeMessage_shouldAllowEmptyRecipientList() throws Exception {

    prepareValidEvent();

    when(applicationEvent.recipientUserIds()).thenReturn(List.of());

    consumer.consumeMessage(PAYLOAD, acknowledgment);

    ArgumentCaptor<MessageNotification> captor = ArgumentCaptor.forClass(MessageNotification.class);

    verify(messageNotificationUseCase).notifyMessageReceived(captor.capture());

    assertEquals(List.of(), captor.getValue().recipientUserIds());

    verify(acknowledgment).acknowledge();
  }

  // --------------------------------------------------
  // INVALID PAYLOAD
  // --------------------------------------------------

  @Test
  void consumeMessage_shouldFailWhenPayloadIsNull() {

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class, () -> consumer.consumeMessage(null, acknowledgment));

    assertEquals("Notification event payload must not be empty", exception.getMessage());

    verifyNoInteractions(objectMapper);
    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  @Test
  void consumeMessage_shouldFailWhenPayloadIsBlank() {

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class, () -> consumer.consumeMessage("  ", acknowledgment));

    assertEquals("Notification event payload must not be empty", exception.getMessage());

    verifyNoInteractions(objectMapper);
    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  @Test
  void consumeMessage_shouldFailWhenJsonIsInvalid() throws Exception {

    JsonProcessingException cause = new JsonProcessingException("Invalid JSON") {};

    when(objectMapper.readValue(PAYLOAD, KafkaEventEnvelope.class)).thenThrow(cause);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals("Failed to deserialize notification event envelope", exception.getMessage());

    assertSame(cause, exception.getCause());

    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  @Test
  void consumeMessage_shouldFailWhenEnvelopeIsNull() throws Exception {

    when(objectMapper.readValue(PAYLOAD, KafkaEventEnvelope.class)).thenReturn(null);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals("Notification event envelope must not be null", exception.getMessage());

    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  @Test
  void consumeMessage_shouldFailWhenEnvelopePayloadIsNull() throws Exception {

    when(objectMapper.readValue(PAYLOAD, KafkaEventEnvelope.class)).thenReturn(envelope);

    when(envelope.payload()).thenReturn(null);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals("Notification event payload must not be null", exception.getMessage());

    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  @Test
  void consumeMessage_shouldFailWhenEnvelopePayloadIsJsonNull() throws Exception {

    when(objectMapper.readValue(PAYLOAD, KafkaEventEnvelope.class)).thenReturn(envelope);

    when(envelope.payload()).thenReturn(payloadNode);
    when(payloadNode.isNull()).thenReturn(true);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals("Notification event payload must not be null", exception.getMessage());

    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  // --------------------------------------------------
  // EVENT VALIDATION
  // --------------------------------------------------

  @Test
  void consumeMessage_shouldFailWhenEventIdIsNull() throws Exception {

    when(objectMapper.readValue(PAYLOAD, KafkaEventEnvelope.class)).thenReturn(envelope);

    when(envelope.eventId()).thenReturn(null);
    when(envelope.payload()).thenReturn(payloadNode);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals("Notification event must contain eventId", exception.getMessage());

    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  @Test
  void consumeMessage_shouldFailWhenEventCannotBeDeserialized() throws Exception {

    prepareEnvelope();

    JsonProcessingException cause = new JsonProcessingException("Invalid event payload") {};

    when(objectMapper.treeToValue(payloadNode, MessageSentEvent.class)).thenThrow(cause);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals("Failed to deserialize notification event", exception.getMessage());

    assertSame(cause, exception.getCause());

    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  @Test
  void consumeMessage_shouldFailWhenDeserializedEventIsNull() throws Exception {

    prepareEnvelope();

    when(objectMapper.treeToValue(payloadNode, MessageSentEvent.class)).thenReturn(null);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals("Notification event must not be null", exception.getMessage());

    verifyNoInteractions(eventMapper);
    verifyNoInteractions(messageNotificationUseCase);
    verifyNoInteractions(acknowledgment);
  }

  @Test
  void consumeMessage_shouldFailWhenApplicationEventIsNull() throws Exception {

    prepareEnvelope();

    when(objectMapper.treeToValue(payloadNode, MessageSentEvent.class))
        .thenReturn(messageSentEvent);

    when(eventMapper.toApplicationEvent(messageSentEvent)).thenReturn(null);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals(
        "Notification event must contain message and sender information", exception.getMessage());

    verifyNoInteractions(messageNotificationUseCase);
    verify(acknowledgment, never()).acknowledge();
  }

  @Test
  void consumeMessage_shouldFailWhenMessageIsNull() throws Exception {

    prepareApplicationEvent();

    when(applicationEvent.message()).thenReturn(null);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals(
        "Notification event must contain message and sender information", exception.getMessage());

    verifyNoInteractions(messageNotificationUseCase);
    verify(acknowledgment, never()).acknowledge();
  }

  @Test
  void consumeMessage_shouldFailWhenSenderIsNull() throws Exception {

    prepareApplicationEvent();

    when(applicationEvent.message()).thenReturn(messageResult);
    when(messageResult.sender()).thenReturn(null);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals(
        "Notification event must contain message and sender information", exception.getMessage());

    verifyNoInteractions(messageNotificationUseCase);
    verify(acknowledgment, never()).acknowledge();
  }

  @Test
  void consumeMessage_shouldFailWhenSenderIdIsNull() throws Exception {

    prepareApplicationEvent();

    when(applicationEvent.message()).thenReturn(messageResult);
    when(messageResult.sender().id()).thenReturn(null);

    InvalidKafkaEventException exception =
        assertThrows(
            InvalidKafkaEventException.class,
            () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertEquals(
        "Notification event must contain message and sender information", exception.getMessage());

    verifyNoInteractions(messageNotificationUseCase);
    verify(acknowledgment, never()).acknowledge();
  }

  // --------------------------------------------------
  // PROCESSING ERRORS
  // --------------------------------------------------

  @Test
  void consumeMessage_shouldNotAcknowledgeWhenNotificationFails() throws Exception {

    prepareValidEvent();

    when(applicationEvent.recipientUserIds()).thenReturn(List.of(RECIPIENT_ID));

    RuntimeException cause = new RuntimeException("Notification processing failed");

    doThrow(cause)
        .when(messageNotificationUseCase)
        .notifyMessageReceived(any(MessageNotification.class));

    RuntimeException exception =
        assertThrows(
            RuntimeException.class, () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertSame(cause, exception);

    verify(messageNotificationUseCase).notifyMessageReceived(any(MessageNotification.class));

    verify(acknowledgment, never()).acknowledge();
  }

  @Test
  void consumeMessage_shouldNotNotifyWhenMapperFails() throws Exception {

    prepareEnvelope();

    RuntimeException cause = new RuntimeException("Mapping failed");

    when(objectMapper.treeToValue(payloadNode, MessageSentEvent.class))
        .thenReturn(messageSentEvent);

    doThrow(cause).when(eventMapper).toApplicationEvent(messageSentEvent);

    RuntimeException exception =
        assertThrows(
            RuntimeException.class, () -> consumer.consumeMessage(PAYLOAD, acknowledgment));

    assertSame(cause, exception);

    verifyNoInteractions(messageNotificationUseCase);
    verify(acknowledgment, never()).acknowledge();
  }

  // --------------------------------------------------
  // TEST HELPERS
  // --------------------------------------------------

  private void prepareEnvelope() throws Exception {

    when(objectMapper.readValue(PAYLOAD, KafkaEventEnvelope.class)).thenReturn(envelope);

    when(envelope.eventId()).thenReturn(EVENT_UUID);
    when(envelope.payload()).thenReturn(payloadNode);
  }

  private void prepareValidEvent() throws Exception {

    prepareEnvelope();

    when(objectMapper.treeToValue(payloadNode, MessageSentEvent.class))
        .thenReturn(messageSentEvent);

    when(eventMapper.toApplicationEvent(messageSentEvent)).thenReturn(applicationEvent);

    when(applicationEvent.message()).thenReturn(messageResult);
    when(applicationEvent.chatType()).thenReturn(ChatType.PRIVATE);
    when(applicationEvent.chatName()).thenReturn("Test chat");

    when(messageResult.id()).thenReturn(MESSAGE_ID);
    when(messageResult.chatId()).thenReturn(CHAT_ID);
    when(messageResult.sender().id()).thenReturn(SENDER_ID);
    when(messageResult.sender().username()).thenReturn("sender");
  }

  private void prepareApplicationEvent() throws Exception {

    prepareEnvelope();

    when(objectMapper.treeToValue(payloadNode, MessageSentEvent.class))
        .thenReturn(messageSentEvent);

    when(eventMapper.toApplicationEvent(messageSentEvent)).thenReturn(applicationEvent);
  }
}
