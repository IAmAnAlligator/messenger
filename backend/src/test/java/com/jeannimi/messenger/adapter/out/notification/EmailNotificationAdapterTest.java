package com.jeannimi.messenger.adapter.out.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.jeannimi.messenger.application.notification.dto.MessageNotification;
import com.jeannimi.messenger.application.port.out.repository.UserRepositoryPort;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.Email;
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

@ExtendWith(MockitoExtension.class)
class EmailNotificationAdapterTest {

  private static final UUID EVENT_UUID = UUID.fromString("00000000-0000-7000-8000-000000000001");

  private static final UUID MESSAGE_UUID = UUID.fromString("00000000-0000-7000-8000-000000000002");

  private static final UUID CHAT_UUID = UUID.fromString("00000000-0000-7000-8000-000000000003");

  private static final UUID SENDER_UUID = UUID.fromString("00000000-0000-7000-8000-000000000004");

  private static final UUID RECIPIENT_UUID =
      UUID.fromString("00000000-0000-7000-8000-000000000005");

  private static final String FROM = "notifications@example.com";
  private static final String EMAIL = "recipient@example.com";
  private static final String SENDER_USERNAME = "sender";
  private static final String CHAT_NAME = "Test Group";
  private static final String HTML = "<html><body>New message</body></html>";

  @Mock private JavaMailSender mailSender;

  @Mock private SpringTemplateEngine templateEngine;

  @Mock private UserRepositoryPort userRepositoryPort;

  @Mock private User recipient;

  private EmailNotificationAdapter adapter;

  private UserId senderId;
  private UserId recipientId;
  private MimeMessage mimeMessage;

  @BeforeEach
  void setUp() {
    adapter = new EmailNotificationAdapter(mailSender, templateEngine, userRepositoryPort);

    ReflectionTestUtils.setField(adapter, "from", FROM);

    senderId = new UserId(SENDER_UUID);
    recipientId = new UserId(RECIPIENT_UUID);

    mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
  }

  @Test
  void shouldSendPrivateChatNotification() throws Exception {
    when(recipient.getEmail()).thenReturn(new Email(EMAIL));
    when(userRepositoryPort.findById(recipientId)).thenReturn(Optional.of(recipient));

    when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

    when(templateEngine.process(eq("email/message-notification-private"), any(Context.class)))
        .thenReturn(HTML);

    adapter.send(privateNotification());

    ArgumentCaptor<Context> contextCaptor = ArgumentCaptor.forClass(Context.class);

    verify(templateEngine)
        .process(eq("email/message-notification-private"), contextCaptor.capture());

    assertThat(contextCaptor.getValue().getVariable("senderUsername")).isEqualTo(SENDER_USERNAME);

    verify(mailSender).send(mimeMessage);

    assertThat(mimeMessage.getSubject()).isEqualTo("You have a new message");

    assertThat(mimeMessage.getFrom()[0].toString()).isEqualTo(FROM);

    assertThat(mimeMessage.getAllRecipients()[0].toString()).isEqualTo(EMAIL);
  }

  @Test
  void shouldSendGroupChatNotification() throws Exception {
    when(recipient.getEmail()).thenReturn(new Email(EMAIL));
    when(userRepositoryPort.findById(recipientId)).thenReturn(Optional.of(recipient));

    when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

    when(templateEngine.process(eq("email/message-notification-group"), any(Context.class)))
        .thenReturn(HTML);

    adapter.send(groupNotification());

    ArgumentCaptor<Context> contextCaptor = ArgumentCaptor.forClass(Context.class);

    verify(templateEngine).process(eq("email/message-notification-group"), contextCaptor.capture());

    Context context = contextCaptor.getValue();

    assertThat(context.getVariable("senderUsername")).isEqualTo(SENDER_USERNAME);

    assertThat(context.getVariable("chatName")).isEqualTo(CHAT_NAME);

    verify(mailSender).send(mimeMessage);

    assertThat(mimeMessage.getSubject()).isEqualTo("New message in " + CHAT_NAME);

    assertThat(mimeMessage.getAllRecipients()[0].toString()).isEqualTo(EMAIL);
  }

  @Test
  void shouldThrowExceptionWhenNotificationHasNoRecipients() {
    MessageNotification notification =
        new MessageNotification(
            new EventId(EVENT_UUID),
            new MessageId(MESSAGE_UUID),
            new ChatId(CHAT_UUID),
            ChatType.PRIVATE,
            null,
            senderId,
            SENDER_USERNAME,
            List.of());

    assertThatThrownBy(() -> adapter.send(notification))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Email notification must have exactly one recipient");

    verifyNoInteractions(userRepositoryPort, mailSender, templateEngine);
  }

  @Test
  void shouldThrowExceptionWhenNotificationHasMultipleRecipients() {
    UserId anotherRecipient = new UserId(UUID.fromString("00000000-0000-7000-8000-000000000006"));

    MessageNotification notification =
        new MessageNotification(
            new EventId(EVENT_UUID),
            new MessageId(MESSAGE_UUID),
            new ChatId(CHAT_UUID),
            ChatType.PRIVATE,
            null,
            senderId,
            SENDER_USERNAME,
            List.of(recipientId, anotherRecipient));

    assertThatThrownBy(() -> adapter.send(notification))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Email notification must have exactly one recipient");

    verifyNoInteractions(userRepositoryPort, mailSender, templateEngine);
  }

  @Test
  void shouldThrowExceptionWhenRecipientDoesNotExist() {
    when(userRepositoryPort.findById(recipientId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> adapter.send(privateNotification()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Recipient not found: " + recipientId);

    verify(userRepositoryPort).findById(recipientId);

    verifyNoInteractions(mailSender, templateEngine);
  }

  @Test
  void shouldThrowMailPreparationExceptionWhenMessagePreparationFails() throws Exception {
    when(userRepositoryPort.findById(recipientId)).thenReturn(Optional.of(recipient));
    when(recipient.getEmail()).thenReturn(new Email(EMAIL));
    when(templateEngine.process(eq("email/message-notification-private"), any(Context.class)))
        .thenReturn(HTML);

    MimeMessage failedMimeMessage = mock(MimeMessage.class);
    when(mailSender.createMimeMessage()).thenReturn(failedMimeMessage);

    doThrow(new MessagingException("Failed to set sender"))
        .when(failedMimeMessage)
        .setFrom(any(InternetAddress.class));

    assertThatThrownBy(() -> adapter.send(privateNotification()))
        .isInstanceOf(MailPreparationException.class)
        .hasMessage("Failed to prepare email notification")
        .hasCauseInstanceOf(MessagingException.class);

    verify(mailSender).createMimeMessage();
    verify(mailSender, never()).send(any(MimeMessage.class));
  }

  private MessageNotification privateNotification() {
    return new MessageNotification(
        new EventId(EVENT_UUID),
        new MessageId(MESSAGE_UUID),
        new ChatId(CHAT_UUID),
        ChatType.PRIVATE,
        null,
        senderId,
        SENDER_USERNAME,
        List.of(recipientId));
  }

  private MessageNotification groupNotification() {
    return new MessageNotification(
        new EventId(EVENT_UUID),
        new MessageId(MESSAGE_UUID),
        new ChatId(CHAT_UUID),
        ChatType.GROUP,
        CHAT_NAME,
        senderId,
        SENDER_USERNAME,
        List.of(recipientId));
  }
}
