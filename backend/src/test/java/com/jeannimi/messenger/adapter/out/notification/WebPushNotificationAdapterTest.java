package com.jeannimi.messenger.adapter.out.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.application.notification.dto.MessageNotification;
import com.jeannimi.messenger.application.port.out.repository.WebPushSubscriptionRepositoryPort;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.notification.WebPushSubscription;
import com.jeannimi.messenger.domain.notification.WebPushSubscriptionId;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.List;
import java.util.UUID;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpResponse;
import org.apache.http.StatusLine;
import org.apache.http.entity.StringEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WebPushNotificationAdapterTest {

  private static final String ENDPOINT = "https://push.example.com/subscription/user-one";

  private static final String OTHER_ENDPOINT = "https://push.example.com/subscription/user-two";

  // Cryptographic initialization is bypassed by mockConstruction(Notification.class).
  private static final String P256DH = "test-p256dh";

  private static final String AUTH = "test-auth";

  private static final UUID EVENT_UUID = UUID.fromString("00000000-0000-7000-8000-000000000001");

  private static final UUID MESSAGE_UUID = UUID.fromString("00000000-0000-7000-8000-000000000002");

  private static final UUID CHAT_UUID = UUID.fromString("00000000-0000-7000-8000-000000000003");

  private static final UUID SENDER_UUID = UUID.fromString("00000000-0000-7000-8000-000000000004");

  private static final UUID RECIPIENT_UUID =
      UUID.fromString("00000000-0000-7000-8000-000000000005");

  private static final UUID SUBSCRIPTION_UUID =
      UUID.fromString("00000000-0000-7000-8000-000000000006");

  private static final UUID OTHER_SUBSCRIPTION_UUID =
      UUID.fromString("00000000-0000-7000-8000-000000000007");

  @Mock private PushService pushService;

  @Mock private WebPushSubscriptionRepositoryPort subscriptionRepository;

  @Mock private HttpResponse response;

  @Mock private StatusLine statusLine;

  @Spy private ObjectMapper objectMapper = new ObjectMapper();

  private WebPushNotificationAdapter adapter;

  private UserId senderId;
  private UserId recipientId;

  @BeforeEach
  void setUp() {
    adapter = new WebPushNotificationAdapter(pushService, objectMapper, subscriptionRepository);

    senderId = new UserId(SENDER_UUID);
    recipientId = new UserId(RECIPIENT_UUID);
  }

  @Test
  void shouldReturnWithoutSendingWhenNoSubscriptionsExist() {

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of());

    adapter.send(privateNotification());

    verify(subscriptionRepository).findAllByUserId(recipientId);
    verifyNoInteractions(pushService);
    verify(subscriptionRepository, never()).save(any());
    verify(subscriptionRepository, never()).deleteByUserIdAndEndpoint(any(), any());
  }

  @Test
  void shouldSendPrivateChatNotification() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    mockSuccessfulResponse(201);

    List<Notification> notifications = sendWithMockedNotification(privateNotification());

    assertThat(notifications).hasSize(1);

    verify(pushService).send(any(Notification.class));
    verify(subscriptionRepository).save(subscription);

    assertThat(subscription.getLastUsedAt()).isNotNull();
  }

  @Test
  void shouldSendGroupChatNotification() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    mockSuccessfulResponse(201);

    List<Notification> notifications = sendWithMockedNotification(groupNotification());

    assertThat(notifications).hasSize(1);

    verify(pushService).send(any(Notification.class));
    verify(subscriptionRepository).save(subscription);

    assertThat(subscription.getLastUsedAt()).isNotNull();
  }

  @Test
  void shouldSaveSubscriptionWhenPushServiceReturns200() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    mockSuccessfulResponse(200);

    sendWithMockedNotification(privateNotification());

    verify(subscriptionRepository).save(subscription);
  }

  @Test
  void shouldDeleteSubscriptionWhenPushServiceReturns404() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    mockResponse(404);

    sendWithMockedNotification(privateNotification());

    verify(subscriptionRepository).deleteByUserIdAndEndpoint(recipientId, ENDPOINT);

    verify(subscriptionRepository, never()).save(subscription);
  }

  @Test
  void shouldDeleteSubscriptionWhenPushServiceReturns410() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    mockResponse(410);

    sendWithMockedNotification(privateNotification());

    verify(subscriptionRepository).deleteByUserIdAndEndpoint(recipientId, ENDPOINT);

    verify(subscriptionRepository, never()).save(subscription);
  }

  @Test
  void shouldThrowExceptionWhenPushServiceReturnsServerError() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    mockResponse(500);

    when(response.getEntity()).thenReturn(new StringEntity("Internal Server Error"));

    assertThatThrownBy(() -> sendWithMockedNotification(privateNotification()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Failed to deliver Web Push notification to all subscriptions")
        .satisfies(
            exception ->
                assertThat(exception.getSuppressed())
                    .singleElement()
                    .isInstanceOf(IllegalStateException.class));

    verify(subscriptionRepository, never()).save(subscription);
    verify(subscriptionRepository, never()).deleteByUserIdAndEndpoint(any(), any());
  }

  @Test
  void shouldThrowExceptionWhenPushServiceThrowsException() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    when(pushService.send(any(Notification.class)))
        .thenThrow(new RuntimeException("Push service unavailable"));

    assertThatThrownBy(() -> sendWithMockedNotification(privateNotification()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Failed to deliver Web Push notification to all subscriptions")
        .satisfies(
            exception ->
                assertThat(exception.getSuppressed())
                    .singleElement()
                    .isInstanceOf(IllegalStateException.class));

    verify(subscriptionRepository, never()).save(subscription);
  }

  @Test
  void shouldContinueSendingWhenOneSubscriptionFails() throws Exception {

    WebPushSubscription firstSubscription = createSubscription(SUBSCRIPTION_UUID, ENDPOINT);

    WebPushSubscription secondSubscription =
        createSubscription(OTHER_SUBSCRIPTION_UUID, OTHER_ENDPOINT);

    when(subscriptionRepository.findAllByUserId(recipientId))
        .thenReturn(List.of(firstSubscription, secondSubscription));

    when(pushService.send(any(Notification.class)))
        .thenThrow(new RuntimeException("First delivery failed"))
        .thenReturn(successfulResponse(201));

    assertThatThrownBy(() -> sendWithMockedNotification(privateNotification()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Failed to deliver Web Push notification to all subscriptions")
        .satisfies(exception -> assertThat(exception.getSuppressed()).hasSize(1));

    verify(pushService, times(2)).send(any(Notification.class));

    verify(subscriptionRepository).save(secondSubscription);
    verify(subscriptionRepository, never()).save(firstSubscription);
  }

  @Test
  void shouldAggregateMultipleDeliveryFailures() throws Exception {

    WebPushSubscription firstSubscription = createSubscription(SUBSCRIPTION_UUID, ENDPOINT);

    WebPushSubscription secondSubscription =
        createSubscription(OTHER_SUBSCRIPTION_UUID, OTHER_ENDPOINT);

    when(subscriptionRepository.findAllByUserId(recipientId))
        .thenReturn(List.of(firstSubscription, secondSubscription));

    when(pushService.send(any(Notification.class)))
        .thenThrow(new RuntimeException("First failure"))
        .thenThrow(new RuntimeException("Second failure"));

    assertThatThrownBy(() -> sendWithMockedNotification(privateNotification()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(exception -> assertThat(exception.getSuppressed()).hasSize(2));

    verify(pushService, times(2)).send(any(Notification.class));
  }

  @Test
  void shouldSendNotificationToAllRecipients() throws Exception {

    UserId secondRecipient = new UserId(UUID.fromString("00000000-0000-7000-8000-000000000008"));

    WebPushSubscription firstSubscription = createSubscription();

    WebPushSubscription secondSubscription =
        createSubscription(OTHER_SUBSCRIPTION_UUID, OTHER_ENDPOINT);

    when(subscriptionRepository.findAllByUserId(recipientId))
        .thenReturn(List.of(firstSubscription));

    when(subscriptionRepository.findAllByUserId(secondRecipient))
        .thenReturn(List.of(secondSubscription));

    mockSuccessfulResponse(201);

    MessageNotification notification =
        new MessageNotification(
            new EventId(EVENT_UUID),
            new MessageId(MESSAGE_UUID),
            new ChatId(CHAT_UUID),
            ChatType.PRIVATE,
            null,
            senderId,
            "sender",
            List.of(recipientId, secondRecipient));

    List<Notification> notifications = sendWithMockedNotification(notification);

    assertThat(notifications).hasSize(2);

    verify(subscriptionRepository).findAllByUserId(recipientId);
    verify(subscriptionRepository).findAllByUserId(secondRecipient);

    verify(pushService, times(2)).send(any(Notification.class));

    verify(subscriptionRepository).save(firstSubscription);
    verify(subscriptionRepository).save(secondSubscription);
  }

  @Test
  void shouldSendToMultipleSubscriptionsOfSameRecipient() throws Exception {

    WebPushSubscription firstSubscription = createSubscription();

    WebPushSubscription secondSubscription =
        createSubscription(OTHER_SUBSCRIPTION_UUID, OTHER_ENDPOINT);

    when(subscriptionRepository.findAllByUserId(recipientId))
        .thenReturn(List.of(firstSubscription, secondSubscription));

    mockSuccessfulResponse(201);

    List<Notification> notifications = sendWithMockedNotification(privateNotification());

    assertThat(notifications).hasSize(2);

    verify(pushService, times(2)).send(any(Notification.class));

    verify(subscriptionRepository).save(firstSubscription);
    verify(subscriptionRepository).save(secondSubscription);
  }

  @Test
  void shouldThrowExceptionWhenPayloadSerializationFails() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    doThrow(new JsonProcessingException("Serialization failed") {})
        .when(objectMapper)
        .writeValueAsBytes(any());

    assertThatThrownBy(() -> adapter.send(privateNotification()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Failed to serialize Web Push payload");

    verifyNoInteractions(pushService);
    verify(subscriptionRepository, never()).save(any());
  }

  @Test
  void shouldNotDeleteSubscriptionWhenPushServiceReturnsOtherClientError() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    mockResponse(403);

    when(response.getEntity()).thenReturn(new StringEntity("Forbidden"));

    assertThatThrownBy(() -> sendWithMockedNotification(privateNotification()))
        .isInstanceOf(IllegalStateException.class);

    verify(subscriptionRepository, never()).deleteByUserIdAndEndpoint(any(), any());
    verify(subscriptionRepository, never()).save(any());
  }

  @Test
  void shouldHandleSuccessfulResponseWithoutEntity() throws Exception {

    WebPushSubscription subscription = createSubscription();

    when(subscriptionRepository.findAllByUserId(recipientId)).thenReturn(List.of(subscription));

    mockResponse(204);

    sendWithMockedNotification(privateNotification());

    verify(subscriptionRepository).save(subscription);
  }

  private MessageNotification privateNotification() {
    return new MessageNotification(
        new EventId(EVENT_UUID),
        new MessageId(MESSAGE_UUID),
        new ChatId(CHAT_UUID),
        ChatType.PRIVATE,
        null,
        senderId,
        "sender",
        List.of(recipientId));
  }

  private MessageNotification groupNotification() {
    return new MessageNotification(
        new EventId(EVENT_UUID),
        new MessageId(MESSAGE_UUID),
        new ChatId(CHAT_UUID),
        ChatType.GROUP,
        "Test Group",
        senderId,
        "sender",
        List.of(recipientId));
  }

  private WebPushSubscription createSubscription() {
    return createSubscription(SUBSCRIPTION_UUID, ENDPOINT);
  }

  private WebPushSubscription createSubscription(UUID id, String endpoint) {
    return WebPushSubscription.create(
        new WebPushSubscriptionId(id), recipientId, endpoint, P256DH, AUTH);
  }

  private List<Notification> sendWithMockedNotification(MessageNotification notification)
      throws Exception {

    try (MockedConstruction<Notification> ignored = mockConstruction(Notification.class)) {

      adapter.send(notification);

      ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);

      verify(pushService, atLeastOnce()).send(captor.capture());

      return captor.getAllValues();
    }
  }

  private void mockSuccessfulResponse(int status) throws Exception {
    mockResponse(status);
  }

  private void mockResponse(int status) throws Exception {
    when(pushService.send(any(Notification.class))).thenReturn(response);
    when(response.getStatusLine()).thenReturn(statusLine);
    when(statusLine.getStatusCode()).thenReturn(status);
  }

  private HttpResponse successfulResponse(int status) {
    HttpResponse successfulResponse = mock(HttpResponse.class);
    StatusLine successfulStatusLine = mock(StatusLine.class);

    when(successfulResponse.getStatusLine()).thenReturn(successfulStatusLine);
    when(successfulStatusLine.getStatusCode()).thenReturn(status);

    return successfulResponse;
  }
}
