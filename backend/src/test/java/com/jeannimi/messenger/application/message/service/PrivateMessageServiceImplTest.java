package com.jeannimi.messenger.application.message.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.application.chat.dto.ChatResult;
import com.jeannimi.messenger.application.chat.service.ChatService;
import com.jeannimi.messenger.application.message.command.FileUploadCommand;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.UserId;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PrivateMessageServiceImplTest {

  @Mock private ChatService chatService;

  @Mock private MessageService messageService;

  @InjectMocks private PrivateMessageServiceImpl privateMessageService;

  private UserId currentUserId;
  private UserId recipientUserId;
  private ChatId chatId;

  private ChatResult chatResult;

  private MessageResult expectedMessageResult;

  @BeforeEach
  void setUp() {
    currentUserId = new UserId(uuid("current-user"));
    recipientUserId = new UserId(uuid("recipient-user"));
    chatId = new ChatId(uuid("private-chat"));

    chatResult =
        new ChatResult(
            chatId,
            null,
            "PRIVATE",
            List.of(),
            Instant.parse("2026-01-01T10:00:00Z"),
            null,
            null,
            0L,
            null);

    expectedMessageResult =
        new MessageResult(
            new MessageId(uuid("message-id")),
            chatId,
            null,
            "Hello!",
            Instant.parse("2026-01-01T10:01:00Z"),
            null);
  }

  // ---------------------------------------------------------------------------
  // sendMessage
  // ---------------------------------------------------------------------------

  @Test
  void sendMessage_shouldCreatePrivateChatAndSendMessage() {
    String content = "Hello!";

    when(chatService.getOrCreatePrivateChat(currentUserId, recipientUserId)).thenReturn(chatResult);

    when(messageService.sendMessage(chatId, currentUserId, content))
        .thenReturn(expectedMessageResult);

    MessageResult result =
        privateMessageService.sendMessage(currentUserId, recipientUserId, content);

    assertThat(result).isSameAs(expectedMessageResult);

    InOrder inOrder = inOrder(chatService, messageService);

    inOrder.verify(chatService).getOrCreatePrivateChat(currentUserId, recipientUserId);

    inOrder.verify(messageService).sendMessage(chatId, currentUserId, content);

    verifyNoMoreInteractions(chatService, messageService);
  }

  @Test
  void sendMessage_shouldPropagateException_whenPrivateChatCreationFails() {
    String content = "Hello!";

    RuntimeException exception = new RuntimeException("Failed to create private chat");

    when(chatService.getOrCreatePrivateChat(currentUserId, recipientUserId)).thenThrow(exception);

    assertThatThrownBy(
            () -> privateMessageService.sendMessage(currentUserId, recipientUserId, content))
        .isSameAs(exception);

    verify(chatService).getOrCreatePrivateChat(currentUserId, recipientUserId);

    verifyNoInteractions(messageService);
  }

  @Test
  void sendMessage_shouldPropagateException_whenMessageSendingFails() {
    String content = "Hello!";

    RuntimeException exception = new RuntimeException("Failed to send message");

    when(chatService.getOrCreatePrivateChat(currentUserId, recipientUserId)).thenReturn(chatResult);

    when(messageService.sendMessage(chatId, currentUserId, content)).thenThrow(exception);

    assertThatThrownBy(
            () -> privateMessageService.sendMessage(currentUserId, recipientUserId, content))
        .isSameAs(exception);

    verify(chatService).getOrCreatePrivateChat(currentUserId, recipientUserId);

    verify(messageService).sendMessage(chatId, currentUserId, content);
  }

  // ---------------------------------------------------------------------------
  // sendFile
  // ---------------------------------------------------------------------------

  @Test
  void sendFile_shouldCreatePrivateChatAndSendFile() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream("file content".getBytes()),
            "document.pdf",
            "application/pdf",
            12L);

    when(chatService.getOrCreatePrivateChat(currentUserId, recipientUserId)).thenReturn(chatResult);

    when(messageService.sendFile(chatId, currentUserId, command)).thenReturn(expectedMessageResult);

    MessageResult result = privateMessageService.sendFile(currentUserId, recipientUserId, command);

    assertThat(result).isSameAs(expectedMessageResult);

    InOrder inOrder = inOrder(chatService, messageService);

    inOrder.verify(chatService).getOrCreatePrivateChat(currentUserId, recipientUserId);

    inOrder.verify(messageService).sendFile(chatId, currentUserId, command);

    verifyNoMoreInteractions(chatService, messageService);
  }

  @Test
  void sendFile_shouldPropagateException_whenPrivateChatCreationFails() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[0]), "document.pdf", "application/pdf", 1L);

    RuntimeException exception = new RuntimeException("Failed to create private chat");

    when(chatService.getOrCreatePrivateChat(currentUserId, recipientUserId)).thenThrow(exception);

    assertThatThrownBy(
            () -> privateMessageService.sendFile(currentUserId, recipientUserId, command))
        .isSameAs(exception);

    verify(chatService).getOrCreatePrivateChat(currentUserId, recipientUserId);

    verifyNoInteractions(messageService);
  }

  @Test
  void sendFile_shouldPropagateException_whenFileSendingFails() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream("file content".getBytes()),
            "document.pdf",
            "application/pdf",
            12L);

    RuntimeException exception = new RuntimeException("Failed to send file");

    when(chatService.getOrCreatePrivateChat(currentUserId, recipientUserId)).thenReturn(chatResult);

    when(messageService.sendFile(chatId, currentUserId, command)).thenThrow(exception);

    assertThatThrownBy(
            () -> privateMessageService.sendFile(currentUserId, recipientUserId, command))
        .isSameAs(exception);

    verify(chatService).getOrCreatePrivateChat(currentUserId, recipientUserId);

    verify(messageService).sendFile(chatId, currentUserId, command);
  }

  // ---------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------

  private UUID uuid(String value) {
    return UUID.nameUUIDFromBytes(value.getBytes());
  }
}
