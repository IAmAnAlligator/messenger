package com.jeannimi.messenger.application.message.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.application.common.pagination.CursorPageQuery;
import com.jeannimi.messenger.application.common.pagination.CursorPageResult;
import com.jeannimi.messenger.application.event.EventType;
import com.jeannimi.messenger.application.event.FileDeletionRequestedEvent;
import com.jeannimi.messenger.application.exception.ForbiddenException;
import com.jeannimi.messenger.application.exception.NotFoundException;
import com.jeannimi.messenger.application.message.command.FileUploadCommand;
import com.jeannimi.messenger.application.message.dto.FileDownloadResult;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import com.jeannimi.messenger.application.message.dto.MessageWithSender;
import com.jeannimi.messenger.application.message.dto.ReadResult;
import com.jeannimi.messenger.application.port.out.common.IdGenerator;
import com.jeannimi.messenger.application.port.out.file.FileStoragePort;
import com.jeannimi.messenger.application.port.out.file.GeneratedThumbnail;
import com.jeannimi.messenger.application.port.out.file.ImageThumbnailPort;
import com.jeannimi.messenger.application.port.out.file.StoredFile;
import com.jeannimi.messenger.application.port.out.messaging.EventPublisherPort;
import com.jeannimi.messenger.application.port.out.repository.ChatMemberRepositoryPort;
import com.jeannimi.messenger.application.port.out.repository.ChatRepositoryPort;
import com.jeannimi.messenger.application.port.out.repository.FileAttachmentRepositoryPort;
import com.jeannimi.messenger.application.port.out.repository.MessageRepositoryPort;
import com.jeannimi.messenger.application.port.out.repository.UserRepositoryPort;
import com.jeannimi.messenger.domain.chat.Chat;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatMember;
import com.jeannimi.messenger.domain.chat.ChatMemberId;
import com.jeannimi.messenger.domain.chat.ChatRole;
import com.jeannimi.messenger.domain.exception.MessageError;
import com.jeannimi.messenger.domain.exception.MessageException;
import com.jeannimi.messenger.domain.message.FileAttachment;
import com.jeannimi.messenger.domain.message.FileAttachmentConstants;
import com.jeannimi.messenger.domain.message.FileAttachmentId;
import com.jeannimi.messenger.domain.message.Message;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import com.jeannimi.messenger.domain.user.Email;
import com.jeannimi.messenger.domain.user.Handle;
import com.jeannimi.messenger.domain.user.PasswordHash;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.domain.user.Username;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

  @Mock private MessageRepositoryPort messageRepository;
  @Mock private ChatRepositoryPort chatRepository;
  @Mock private ChatMemberRepositoryPort chatMemberRepository;
  @Mock private UserRepositoryPort userRepository;
  @Mock private EventPublisherPort eventPublisher;
  @Mock private FileStoragePort fileStoragePort;
  @Mock private FileAttachmentRepositoryPort fileAttachmentRepository;
  @Mock private IdGenerator idGenerator;
  @Mock private ImageThumbnailPort imageThumbnailPort;

  @InjectMocks private MessageServiceImpl messageService;

  private User sender;
  private User recipient;
  private User thirdUser;

  private UserId senderId;
  private UserId recipientId;
  private UserId thirdUserId;

  private Chat chat;
  private ChatId chatId;

  private ChatMember senderMember;
  private ChatMember recipientMember;
  private ChatMember thirdMember;

  private Message message;
  private MessageId messageId;

  private final AtomicInteger idCounter = new AtomicInteger();

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  @BeforeEach
  void setUp() {
    sender = createUser("user001");
    recipient = createUser("user002");
    thirdUser = createUser("user003");

    senderId = sender.getId();
    recipientId = recipient.getId();
    thirdUserId = thirdUser.getId();

    chatId = new ChatId(uuid("chat001"));

    senderMember = createMember("member001", sender, ChatRole.ADMIN);
    recipientMember = createMember("member002", recipient, ChatRole.MEMBER);
    thirdMember = createMember("member003", thirdUser, ChatRole.MEMBER);

    chat =
        Chat.createGroup(chatId, "Test group", List.of(senderMember, recipientMember, thirdMember));

    messageId = new MessageId(uuid("message001"));

    message =
        Message.reconstitute(
            messageId,
            chatId,
            senderId,
            "Hello, Messenger!",
            CREATED_AT,
            com.jeannimi.messenger.domain.message.MessageType.TEXT,
            null);
  }

  // ---------------------------------------------------------
  // sendMessage
  // ---------------------------------------------------------

  @Test
  void sendMessage_shouldSendMessage_whenChatAndUserAreValid() {
    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
    when(idGenerator.generate()).thenReturn(uuid("message002"));
    when(messageRepository.save(any(Message.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember, thirdMember));

    MessageResult result = messageService.sendMessage(chatId, senderId, "Hello!");

    assertThat(result).isNotNull();
    assertThat(result.content()).isEqualTo("Hello!");
    assertThat(result.chatId()).isEqualTo(chatId);

    verify(messageRepository).save(any(Message.class));
    verify(chatRepository).save(chat);
    verify(eventPublisher).publish(eq(EventType.MESSAGE_CREATED), any(AggregateId.class), any());
  }

  @Test
  void sendMessage_shouldThrowNotFound_whenChatDoesNotExist() {
    when(chatRepository.findById(chatId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.sendMessage(chatId, senderId, "Hello!"))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Chat not found");

    verify(messageRepository, never()).save(any());
    verify(userRepository, never()).findById(any());
  }

  @Test
  void sendMessage_shouldThrowForbidden_whenSenderIsNotMember() {
    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(false);

    assertThatThrownBy(() -> messageService.sendMessage(chatId, senderId, "Hello!"))
        .isInstanceOf(ForbiddenException.class)
        .hasMessage("You are not a member of this chat");

    verify(messageRepository, never()).save(any());
    verify(userRepository, never()).findById(any());
  }

  @Test
  void sendMessage_shouldThrowNotFound_whenSenderDoesNotExist() {
    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.sendMessage(chatId, senderId, "Hello!"))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("User not found");

    verify(messageRepository, never()).save(any());
  }

  @Test
  void sendMessage_shouldPublishEventForAllChatMembers() {
    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
    when(idGenerator.generate()).thenReturn(uuid("message003"));
    when(messageRepository.save(any(Message.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember, thirdMember));

    messageService.sendMessage(chatId, senderId, "Hello!");

    verify(chatMemberRepository).findAllByChatId(chatId);
    verify(eventPublisher).publish(eq(EventType.MESSAGE_CREATED), any(AggregateId.class), any());
  }

  // ---------------------------------------------------------
  // getMessage
  // ---------------------------------------------------------

  @Test
  void getMessage_shouldReturnMessage_whenUserIsMember() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(message, sender)));

    MessageResult result = messageService.getMessage(chatId, messageId, recipientId);

    assertThat(result).isNotNull();
    assertThat(result.id()).isEqualTo(messageId);
    assertThat(result.chatId()).isEqualTo(chatId);
    assertThat(result.content()).isEqualTo("Hello, Messenger!");
  }

  @Test
  void getMessage_shouldThrowForbidden_whenUserIsNotMember() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(false);

    assertThatThrownBy(() -> messageService.getMessage(chatId, messageId, recipientId))
        .isInstanceOf(ForbiddenException.class)
        .hasMessage("You are not a member of this chat");

    verify(messageRepository, never()).findByIdAndChatId(any(), any());
  }

  @Test
  void getMessage_shouldThrowNotFound_whenMessageDoesNotExist() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.getMessage(chatId, messageId, recipientId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Message not found");
  }

  // ---------------------------------------------------------
  // getMessages
  // ---------------------------------------------------------

  @Test
  void getMessages_shouldReturnFirstPage_whenCursorIsNull() {
    CursorPageQuery<MessageId> query = new CursorPageQuery<>(null, null, 2);

    Message secondMessage = createMessage("message002", "Second message");
    Message thirdMessage = createMessage("message003", "Third message");

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findWithSenderByChatId(chatId, 3))
        .thenReturn(
            List.of(
                new MessageWithSender(message, sender),
                new MessageWithSender(secondMessage, sender)));

    CursorPageResult<MessageResult, MessageId> result =
        messageService.getMessages(chatId, recipientId, query);

    assertThat(result.content()).hasSize(2);
    assertThat(result.hasNext()).isFalse();
    assertThat(result.nextCursor()).isNull();

    verify(messageRepository).findWithSenderByChatId(chatId, 3);
    verify(messageRepository, never())
        .findWithSenderByChatIdAndCursor(any(), any(), any(), any(Integer.class));
  }

  @Test
  void getMessages_shouldReturnNextCursor_whenMoreMessagesExist() {
    CursorPageQuery<MessageId> query = new CursorPageQuery<>(null, null, 2);

    Message secondMessage = createMessage("message002", "Second message");
    Message thirdMessage = createMessage("message003", "Third message");

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findWithSenderByChatId(chatId, 3))
        .thenReturn(
            List.of(
                new MessageWithSender(message, sender),
                new MessageWithSender(secondMessage, sender),
                new MessageWithSender(thirdMessage, sender)));

    CursorPageResult<MessageResult, MessageId> result =
        messageService.getMessages(chatId, recipientId, query);

    assertThat(result.content()).hasSize(2);
    assertThat(result.hasNext()).isTrue();
    assertThat(result.nextCursor()).isNotNull();
    assertThat(result.nextCursor().id()).isEqualTo(secondMessage.getId());
  }

  @Test
  void getMessages_shouldUseCursor_whenCursorIsProvided() {
    CursorPageQuery<MessageId> query = new CursorPageQuery<>(messageId, CREATED_AT, 2);

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findWithSenderByChatIdAndCursor(chatId, CREATED_AT, messageId, 3))
        .thenReturn(List.of(new MessageWithSender(message, sender)));

    CursorPageResult<MessageResult, MessageId> result =
        messageService.getMessages(chatId, recipientId, query);

    assertThat(result.content()).hasSize(1);
    assertThat(result.hasNext()).isFalse();

    verify(messageRepository).findWithSenderByChatIdAndCursor(chatId, CREATED_AT, messageId, 3);
  }

  @Test
  void getMessages_shouldReturnEmptyPage_whenNoMessagesExist() {
    CursorPageQuery<MessageId> query = new CursorPageQuery<>(null, null, 20);

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findWithSenderByChatId(chatId, 21)).thenReturn(List.of());

    CursorPageResult<MessageResult, MessageId> result =
        messageService.getMessages(chatId, recipientId, query);

    assertThat(result.content()).isEmpty();
    assertThat(result.hasNext()).isFalse();
    assertThat(result.nextCursor()).isNull();
  }

  @Test
  void getMessages_shouldThrowForbidden_whenUserIsNotMember() {
    CursorPageQuery<MessageId> query = new CursorPageQuery<>(null, null, 20);

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(false);

    assertThatThrownBy(() -> messageService.getMessages(chatId, recipientId, query))
        .isInstanceOf(ForbiddenException.class);

    verify(messageRepository, never()).findWithSenderByChatId(any(), any(Integer.class));
  }

  // ---------------------------------------------------------
  // getFile
  // ---------------------------------------------------------

  @Test
  void getFile_shouldReturnFile_whenAttachmentExists() {
    FileAttachment attachment = createAttachment("attachment001", "document.pdf", null);
    Message fileMessage = createFileMessage("filemessage001", attachment);

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(fileMessage, sender)));
    when(fileStoragePort.load(attachment.getStorageFileName()))
        .thenReturn(new ByteArrayInputStream("file content".getBytes(StandardCharsets.UTF_8)));

    FileDownloadResult result = messageService.getFile(chatId, messageId, recipientId);

    assertThat(result).isNotNull();
    verify(fileStoragePort).load(attachment.getStorageFileName());
  }

  @Test
  void getFile_shouldThrowNotFound_whenMessageDoesNotExist() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.getFile(chatId, messageId, recipientId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Message not found");
  }

  @Test
  void getFile_shouldThrowNotFound_whenMessageHasNoAttachment() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(message, sender)));

    assertThatThrownBy(() -> messageService.getFile(chatId, messageId, recipientId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Message does not contain a file");

    verify(fileStoragePort, never()).load(any());
  }

  @Test
  void getFile_shouldThrowForbidden_whenUserIsNotMember() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(false);

    assertThatThrownBy(() -> messageService.getFile(chatId, messageId, recipientId))
        .isInstanceOf(ForbiddenException.class);

    verify(messageRepository, never()).findByIdAndChatId(any(), any());
  }

  // ---------------------------------------------------------
  // getThumbnail
  // ---------------------------------------------------------

  @Test
  void getThumbnail_shouldReturnJpegThumbnail() {
    FileAttachment attachment = createAttachment("attachment002", "photo.jpg", "image/jpeg");
    Message fileMessage = createFileMessage("filemessage002", attachment);

    byte[] thumbnail = new byte[] {1, 2, 3, 4};

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(fileMessage, sender)));
    when(fileStoragePort.loadThumbnail(attachment.getStorageFileName(), ".jpg"))
        .thenReturn(thumbnail);

    FileDownloadResult result = messageService.getThumbnail(chatId, messageId, recipientId);

    assertThat(result).isNotNull();
    verify(fileStoragePort).loadThumbnail(attachment.getStorageFileName(), ".jpg");
  }

  @Test
  void getThumbnail_shouldReturnPngThumbnail() {
    FileAttachment attachment = createAttachment("attachment003", "photo.png", "image/png");
    Message fileMessage = createFileMessage("filemessage003", attachment);

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(fileMessage, sender)));
    when(fileStoragePort.loadThumbnail(attachment.getStorageFileName(), ".png"))
        .thenReturn(new byte[] {1, 2, 3});

    FileDownloadResult result = messageService.getThumbnail(chatId, messageId, recipientId);

    assertThat(result).isNotNull();
    verify(fileStoragePort).loadThumbnail(attachment.getStorageFileName(), ".png");
  }

  @Test
  void getThumbnail_shouldThrowNotFound_whenMessageHasNoAttachment() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(message, sender)));

    assertThatThrownBy(() -> messageService.getThumbnail(chatId, messageId, recipientId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Thumbnail not found");
  }

  @Test
  void getThumbnail_shouldThrowNotFound_whenAttachmentHasNoThumbnail() {
    FileAttachment attachment = createAttachment("attachment004", "document.pdf", null);
    Message fileMessage = createFileMessage("filemessage004", attachment);

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(fileMessage, sender)));

    assertThatThrownBy(() -> messageService.getThumbnail(chatId, messageId, recipientId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Thumbnail not found");

    verify(fileStoragePort, never()).loadThumbnail(any(), any());
  }

  @Test
  void getThumbnail_shouldThrowNotFound_whenMessageDoesNotExist() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.getThumbnail(chatId, messageId, recipientId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Message not found");
  }

  // ---------------------------------------------------------
  // markAsRead
  // ---------------------------------------------------------

  @Test
  void markAsRead_shouldUpdateLastReadMessage_whenMessageBelongsToAnotherUser() {
    ChatMember chatMember = createMember("readmember001", recipient, ChatRole.MEMBER);

    when(chatMemberRepository.findByChatIdAndUserId(chatId, recipientId))
        .thenReturn(Optional.of(chatMember));
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(message, sender)));
    when(chatMemberRepository.updateLastReadMessageId(chatId, recipientId, messageId))
        .thenReturn(1);

    ReadResult result = messageService.markAsRead(chatId, messageId, recipientId);

    assertThat(result).isNotNull();
    assertThat(result.changed()).isTrue();

    verify(chatMemberRepository).updateLastReadMessageId(chatId, recipientId, messageId);
    verify(eventPublisher).publish(eq(EventType.MESSAGE_READ), any(AggregateId.class), any());
  }

  @Test
  void markAsRead_shouldNotPublishEvent_whenMessageWasSentByCurrentUser() {
    ChatMember chatMember = createMember("readmember002", sender, ChatRole.ADMIN);

    when(chatMemberRepository.findByChatIdAndUserId(chatId, senderId))
        .thenReturn(Optional.of(chatMember));
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(message, sender)));

    ReadResult result = messageService.markAsRead(chatId, messageId, senderId);

    assertThat(result).isNotNull();
    assertThat(result.changed()).isFalse();

    verify(chatMemberRepository, never()).updateLastReadMessageId(any(), any(), any());
    verify(eventPublisher, never()).publish(any(), any(), any());
  }

  @Test
  void markAsRead_shouldReturnNotUpdated_whenRepositoryUpdatesZeroRows() {
    ChatMember chatMember = createMember("readmember003", recipient, ChatRole.MEMBER);

    when(chatMemberRepository.findByChatIdAndUserId(chatId, recipientId))
        .thenReturn(Optional.of(chatMember));
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(message, sender)));
    when(chatMemberRepository.updateLastReadMessageId(chatId, recipientId, messageId))
        .thenReturn(0);

    ReadResult result = messageService.markAsRead(chatId, messageId, recipientId);

    assertThat(result).isNotNull();
    assertThat(result.changed()).isFalse();

    verify(eventPublisher, never()).publish(any(), any(), any());
  }

  @Test
  void markAsRead_shouldThrowNotFound_whenChatMemberDoesNotExist() {
    when(chatMemberRepository.findByChatIdAndUserId(chatId, recipientId))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.markAsRead(chatId, messageId, recipientId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Chat member not found");

    verify(messageRepository, never()).findByIdAndChatId(any(), any());
  }

  @Test
  void markAsRead_shouldThrowNotFound_whenMessageDoesNotExist() {
    ChatMember chatMember = createMember("readmember004", recipient, ChatRole.MEMBER);

    when(chatMemberRepository.findByChatIdAndUserId(chatId, recipientId))
        .thenReturn(Optional.of(chatMember));
    when(messageRepository.findByIdAndChatId(messageId, chatId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.markAsRead(chatId, messageId, recipientId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Message not found");
  }

  // ---------------------------------------------------------
  // deleteMessage
  // ---------------------------------------------------------

  @Test
  void deleteMessage_shouldDeleteMessage_whenCurrentUserIsSender() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(message, sender)));
    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember, thirdMember));
    when(messageRepository.findPreviousMessageId(chatId, CREATED_AT, messageId))
        .thenReturn(Optional.empty());

    messageService.deleteMessage(chatId, messageId, senderId);

    verify(messageRepository).delete(message);
    verify(chatMemberRepository).replaceLastReadMessageIdForDeletedMessage(chatId, messageId, null);
    verify(eventPublisher).publish(eq(EventType.MESSAGE_DELETED), any(AggregateId.class), any());
  }

  @Test
  void deleteMessage_shouldThrowForbidden_whenCurrentUserIsNotSender() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, recipientId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(message, sender)));

    assertThatThrownBy(() -> messageService.deleteMessage(chatId, messageId, recipientId))
        .isInstanceOf(ForbiddenException.class)
        .hasMessage("Only sender can delete message");

    verify(messageRepository, never()).delete(any());
    verify(eventPublisher, never()).publish(any(), any(), any());
  }

  @Test
  void deleteMessage_shouldThrowNotFound_whenMessageDoesNotExist() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(messageRepository.findByIdAndChatId(messageId, chatId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.deleteMessage(chatId, messageId, senderId))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Message not found");

    verify(messageRepository, never()).delete(any());
  }

  @Test
  void deleteMessage_shouldThrowForbidden_whenUserIsNotMember() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(false);

    assertThatThrownBy(() -> messageService.deleteMessage(chatId, messageId, senderId))
        .isInstanceOf(ForbiddenException.class);

    verify(messageRepository, never()).findByIdAndChatId(any(), any());
  }

  @Test
  void deleteMessage_shouldPublishFileDeletion_whenMessageHasAttachment() {
    FileAttachment attachment = createAttachment("attachment005", "document.pdf", null);

    Message fileMessage = createFileMessage("filemessage005", attachment);
    MessageId fileMessageId = fileMessage.getId();

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(messageRepository.findByIdAndChatId(fileMessageId, chatId))
        .thenReturn(Optional.of(new MessageWithSender(fileMessage, sender)));

    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember));

    when(messageRepository.findPreviousMessageId(eq(chatId), any(Instant.class), eq(fileMessageId)))
        .thenReturn(Optional.empty());

    messageService.deleteMessage(chatId, fileMessageId, senderId);

    verify(messageRepository).delete(fileMessage);

    verify(eventPublisher)
        .publish(
            eq(EventType.FILE_DELETION_REQUESTED),
            eq(new AggregateId(attachment.getId().value())),
            any(FileDeletionRequestedEvent.class));
  }

  // ---------------------------------------------------------
  // deleteAllByChat
  // ---------------------------------------------------------

  @Test
  void deleteAllByChat_shouldDeleteMessages_whenChatHasNoAttachments() {
    when(messageRepository.findAttachmentsByChatId(chatId)).thenReturn(List.of());
    when(messageRepository.deleteByChatId(chatId)).thenReturn(3);

    messageService.deleteAllByChat(chatId);

    verify(messageRepository).deleteByChatId(chatId);
    verify(fileAttachmentRepository, never()).deleteAllByIds(any());
    verify(eventPublisher, never()).publish(any(), any(), any());
  }

  @Test
  void deleteAllByChat_shouldDeleteAttachmentsAndPublishEvents() {
    FileAttachment first = createAttachment("attachment006", "first.pdf", null);
    FileAttachment second = createAttachment("attachment007", "second.pdf", null);

    when(messageRepository.findAttachmentsByChatId(chatId)).thenReturn(List.of(first, second));
    when(messageRepository.deleteByChatId(chatId)).thenReturn(2);
    when(fileAttachmentRepository.deleteAllByIds(any())).thenReturn(2);

    messageService.deleteAllByChat(chatId);

    verify(messageRepository).deleteByChatId(chatId);
    verify(fileAttachmentRepository).deleteAllByIds(List.of(first.getId(), second.getId()));

    verify(eventPublisher, org.mockito.Mockito.times(2))
        .publish(eq(EventType.FILE_DELETION_REQUESTED), any(AggregateId.class), any());
  }

  @Test
  void deleteAllByChat_shouldHandleEmptyChat() {
    when(messageRepository.findAttachmentsByChatId(chatId)).thenReturn(List.of());
    when(messageRepository.deleteByChatId(chatId)).thenReturn(0);

    messageService.deleteAllByChat(chatId);

    verify(messageRepository).deleteByChatId(chatId);
    verify(fileAttachmentRepository, never()).deleteAllByIds(any());
  }

  // ---------------------------------------------------------
  // sendFile
  // ---------------------------------------------------------

  @Test
  void sendFile_shouldSendFile_whenFileIsValid() {
    byte[] content = "PDF content".getBytes(StandardCharsets.UTF_8);
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(content), "document.pdf", "application/pdf", content.length);

    StoredFile storedFile = new StoredFile("stored-document");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
    when(fileStoragePort.store(any(), eq("document.pdf"))).thenReturn(storedFile);
    when(fileStoragePort.detectContentType("stored-document")).thenReturn("application/pdf");
    when(idGenerator.generate()).thenReturn(uuid("attachment008"), uuid("filemessage008"));
    when(messageRepository.save(any(Message.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember, thirdMember));

    MessageResult result = messageService.sendFile(chatId, senderId, command);

    assertThat(result).isNotNull();
    assertThat(result.attachment()).isNotNull();
    assertThat(result.attachment().originalFileName()).isEqualTo("document.pdf");

    verify(fileStoragePort).store(any(), eq("document.pdf"));
    verify(messageRepository).save(any(Message.class));
    verify(chatRepository).save(chat);
    verify(eventPublisher).publish(eq(EventType.MESSAGE_CREATED), any(AggregateId.class), any());
  }

  @Test
  void sendFile_shouldThrowFileEmpty_whenCommandIsNull() {
    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, null))
        .isInstanceOf(MessageException.class)
        .extracting(exception -> ((MessageException) exception).getError())
        .isEqualTo(MessageError.FILE_EMPTY);

    verify(fileStoragePort, never()).store(any(), any());
  }

  @Test
  void sendFile_shouldThrowFileEmpty_whenSizeIsZero() {
    FileUploadCommand command =
        new FileUploadCommand(new ByteArrayInputStream(new byte[0]), "empty.txt", "text/plain", 0);

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .extracting(exception -> ((MessageException) exception).getError())
        .isEqualTo(MessageError.FILE_EMPTY);

    verify(chatRepository, never()).findById(any());
    verify(fileStoragePort, never()).store(any(), any());
  }

  @Test
  void sendFile_shouldThrowFileTooLarge_whenSizeExceedsLimit() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1}),
            "large.bin",
            "application/octet-stream",
            10L * 1024 * 1024 + 1);

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .extracting(exception -> ((MessageException) exception).getError())
        .isEqualTo(MessageError.FILE_TOO_LARGE);

    verify(chatRepository, never()).findById(any());
    verify(fileStoragePort, never()).store(any(), any());
  }

  @Test
  void sendFile_shouldThrowNotFound_whenChatDoesNotExist() {
    FileUploadCommand command = createUploadCommand("document.pdf");

    when(chatRepository.findById(chatId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Chat not found");

    verify(fileStoragePort, never()).store(any(), any());
  }

  @Test
  void sendFile_shouldThrowForbidden_whenSenderIsNotMember() {
    FileUploadCommand command = createUploadCommand("document.pdf");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(false);

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(ForbiddenException.class);

    verify(fileStoragePort, never()).store(any(), any());
  }

  @Test
  void sendFile_shouldThrowNotFound_whenSenderDoesNotExist() {
    FileUploadCommand command = createUploadCommand("document.pdf");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("User not found");

    verify(fileStoragePort, never()).store(any(), any());
  }

  @Test
  void sendFile_shouldGenerateThumbnail_whenFileIsJpeg() {
    byte[] content = new byte[] {1, 2, 3};
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(content), "photo.jpg", "image/jpeg", content.length);

    StoredFile storedFile = new StoredFile("stored-photo");
    GeneratedThumbnail thumbnail = new GeneratedThumbnail(new byte[] {4, 5, 6}, "image/jpeg");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
    when(fileStoragePort.store(any(), eq("photo.jpg"))).thenReturn(storedFile);
    when(fileStoragePort.detectContentType("stored-photo")).thenReturn("image/jpeg");
    when(fileStoragePort.load("stored-photo")).thenReturn(new ByteArrayInputStream(content));
    when(imageThumbnailPort.generate(any())).thenReturn(thumbnail);
    when(idGenerator.generate()).thenReturn(uuid("attachment009"), uuid("filemessage009"));
    when(messageRepository.save(any(Message.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember));

    MessageResult result = messageService.sendFile(chatId, senderId, command);

    assertThat(result.attachment()).isNotNull();

    verify(imageThumbnailPort).generate(any());
    verify(fileStoragePort).storeThumbnail("stored-photo", thumbnail.content(), ".jpg");
  }

  @Test
  void sendFile_shouldNotGenerateThumbnail_whenFileIsPdf() {
    FileUploadCommand command = createUploadCommand("document.pdf");
    StoredFile storedFile = new StoredFile("stored-pdf");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
    when(fileStoragePort.store(any(), eq("document.pdf"))).thenReturn(storedFile);
    when(fileStoragePort.detectContentType("stored-pdf")).thenReturn("application/pdf");
    when(idGenerator.generate()).thenReturn(uuid("attachment010"), uuid("filemessage010"));
    when(messageRepository.save(any(Message.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember));

    messageService.sendFile(chatId, senderId, command);

    verify(imageThumbnailPort, never()).generate(any());
    verify(fileStoragePort, never()).storeThumbnail(any(), any(), any());
  }

  @Test
  void sendFile_shouldUseOctetStream_whenDetectedContentTypeIsNull() {
    FileUploadCommand command = createUploadCommand("unknown.bin");
    StoredFile storedFile = new StoredFile("stored-unknown");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
    when(fileStoragePort.store(any(), eq("unknown.bin"))).thenReturn(storedFile);
    when(fileStoragePort.detectContentType("stored-unknown")).thenReturn(null);
    when(idGenerator.generate()).thenReturn(uuid("attachment011"), uuid("filemessage011"));
    when(messageRepository.save(any(Message.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember));

    MessageResult result = messageService.sendFile(chatId, senderId, command);

    assertThat(result.attachment().contentType()).isEqualTo("application/octet-stream");
  }

  @Test
  void sendFile_shouldSanitizeFileName() {
    FileUploadCommand command = createUploadCommand("../../documents/report.pdf");
    StoredFile storedFile = new StoredFile("stored-report");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
    when(fileStoragePort.store(any(), eq("report.pdf"))).thenReturn(storedFile);
    when(fileStoragePort.detectContentType("stored-report")).thenReturn("application/pdf");
    when(idGenerator.generate()).thenReturn(uuid("attachment012"), uuid("filemessage012"));
    when(messageRepository.save(any(Message.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember));

    MessageResult result = messageService.sendFile(chatId, senderId, command);

    assertThat(result.attachment().originalFileName()).isEqualTo("report.pdf");
    verify(fileStoragePort).store(any(), eq("report.pdf"));
  }

  @Test
  void sendFile_shouldDeleteStoredFile_whenProcessingFails() {
    FileUploadCommand command = createUploadCommand("document.pdf");
    StoredFile storedFile = new StoredFile("stored-document");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);
    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
    when(fileStoragePort.store(any(), eq("document.pdf"))).thenReturn(storedFile);
    when(fileStoragePort.detectContentType("stored-document"))
        .thenThrow(new IllegalStateException("Storage metadata error"));

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Storage metadata error");

    verify(fileStoragePort).delete("stored-document");
    verify(messageRepository, never()).save(any());
  }

  @Test
  void sendFile_shouldThrowMessageException_whenInputStreamCloseThrowsIOException()
      throws IOException {
    InputStream inputStream = mock(InputStream.class);

    FileUploadCommand command =
        new FileUploadCommand(inputStream, "document.pdf", "application/pdf", 12L);

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    doThrow(new IOException("Disk read error")).when(inputStream).close();

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .hasMessage("Failed to read uploaded file");

    verify(fileStoragePort).store(inputStream, "document.pdf");

    verify(fileStoragePort, never()).delete(anyString());
    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendFile_shouldAddSuppressedException_whenFileCleanupFails() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream("file content".getBytes()),
            "document.pdf",
            "application/pdf",
            12L);

    StoredFile storedFile = new StoredFile("stored-document-123");

    RuntimeException originalException = new RuntimeException("Failed to detect content type");

    RuntimeException cleanupException = new RuntimeException("Failed to delete stored file");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    when(fileStoragePort.store(any(InputStream.class), eq("document.pdf"))).thenReturn(storedFile);

    when(fileStoragePort.detectContentType(storedFile.storageFileName()))
        .thenThrow(originalException);

    doThrow(cleanupException).when(fileStoragePort).delete(storedFile.storageFileName());

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isSameAs(originalException)
        .satisfies(
            exception -> assertThat(exception.getSuppressed()).containsExactly(cleanupException));

    verify(fileStoragePort).store(any(InputStream.class), eq("document.pdf"));

    verify(fileStoragePort).detectContentType(storedFile.storageFileName());

    verify(fileStoragePort).delete(storedFile.storageFileName());

    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendFile_shouldThrowMessageException_whenThumbnailInputStreamCloseFails() throws Exception {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream("image content".getBytes()), "image.jpg", "image/jpeg", 12L);

    StoredFile storedFile = new StoredFile("stored-image-123");

    InputStream originalInputStream = mock(InputStream.class);

    GeneratedThumbnail thumbnail = new GeneratedThumbnail("thumbnail".getBytes(), "image/jpeg");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    when(fileStoragePort.store(any(InputStream.class), eq("image.jpg"))).thenReturn(storedFile);

    when(fileStoragePort.detectContentType(storedFile.storageFileName())).thenReturn("image/jpeg");

    when(fileStoragePort.load(storedFile.storageFileName())).thenReturn(originalInputStream);

    when(imageThumbnailPort.generate(originalInputStream)).thenReturn(thumbnail);

    doNothing()
        .when(fileStoragePort)
        .storeThumbnail(storedFile.storageFileName(), thumbnail.content(), thumbnail.extension());

    doThrow(new IOException("Failed to close original image")).when(originalInputStream).close();

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .hasMessage("Failed to generate image thumbnail");

    verify(fileStoragePort).load(storedFile.storageFileName());

    verify(imageThumbnailPort).generate(originalInputStream);

    verify(fileStoragePort)
        .storeThumbnail(storedFile.storageFileName(), thumbnail.content(), thumbnail.extension());

    verify(fileStoragePort).delete(storedFile.storageFileName());

    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendFile_shouldThrowMessageException_whenFileNameIsNull() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1}), null, "application/pdf", 1L);

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .hasMessage("File name must not be empty");

    verifyNoInteractions(fileStoragePort);
    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendFile_shouldThrowMessageException_whenFileNameIsBlank() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1}), "   ", "application/pdf", 1L);

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .hasMessage("File name must not be empty");

    verifyNoInteractions(fileStoragePort);
    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendFile_shouldThrowMessageException_whenFileNameContainsOnlyPath() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1}), "/home/user/", "application/pdf", 1L);

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .hasMessage("File name must not be empty");

    verifyNoInteractions(fileStoragePort);
    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendFile_shouldThrowMessageException_whenFileNameContainsControlCharacter() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1}), "document\n.pdf", "application/pdf", 1L);

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .hasMessage("File name contains invalid characters");

    verifyNoInteractions(fileStoragePort);
    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendFile_shouldThrowMessageException_whenFileNameIsTooLong() {
    String fileName = "a".repeat(FileAttachmentConstants.MAX_FILE_NAME_LENGTH + 1);

    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1}), fileName, "application/pdf", 1L);

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    assertThatThrownBy(() -> messageService.sendFile(chatId, senderId, command))
        .isInstanceOf(MessageException.class)
        .hasMessage("File name is too long");

    verifyNoInteractions(fileStoragePort);
    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendFile_shouldSanitizeFileName_whenFileNameContainsPath() {
    FileUploadCommand command =
        new FileUploadCommand(
            new ByteArrayInputStream(new byte[] {1}),
            "C:\\Users\\Alex\\document.pdf",
            "application/pdf",
            1L);

    StoredFile storedFile = new StoredFile("stored-document");

    when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

    when(chatMemberRepository.existsByChatIdAndUserId(chatId, senderId)).thenReturn(true);

    when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));

    when(fileStoragePort.store(any(InputStream.class), eq("document.pdf"))).thenReturn(storedFile);

    when(fileStoragePort.detectContentType(storedFile.storageFileName()))
        .thenReturn("application/pdf");

    when(idGenerator.generate()).thenReturn(uuid("attachment-id"), uuid("message-id"));

    when(messageRepository.save(any(Message.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    when(chatMemberRepository.findAllByChatId(chatId))
        .thenReturn(List.of(senderMember, recipientMember));

    MessageResult result = messageService.sendFile(chatId, senderId, command);

    assertThat(result).isNotNull();
    assertThat(result.attachment()).isNotNull();

    verify(fileStoragePort).store(any(InputStream.class), eq("document.pdf"));

    verify(messageRepository).save(any(Message.class));
    verify(chatRepository).save(chat);

    verify(eventPublisher).publish(eq(EventType.MESSAGE_CREATED), any(AggregateId.class), any());
  }

  // ---------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------

  private User createUser(String suffix) {
    String number = suffix.substring(suffix.length() - 3);

    return User.create(
        new UserId(uuid(suffix)),
        new Handle("usr" + number + "1"),
        new Username("User " + number),
        new Email("user" + number + "@mail.com"),
        new PasswordHash("password-hash"),
        Role.USER);
  }

  private ChatMember createMember(String suffix, User user, ChatRole role) {
    return ChatMember.create(new ChatMemberId(uuid(suffix)), user, role);
  }

  private Message createMessage(String suffix, String content) {
    return Message.reconstitute(
        new MessageId(uuid(suffix)),
        chatId,
        senderId,
        content,
        CREATED_AT.plusSeconds(idCounter.incrementAndGet()),
        com.jeannimi.messenger.domain.message.MessageType.TEXT,
        null);
  }

  private FileAttachment createAttachment(
      String suffix, String fileName, String thumbnailContentType) {

    return FileAttachment.create(
        new FileAttachmentId(uuid(suffix)),
        fileName,
        "storage-" + suffix,
        fileName.endsWith(".pdf") ? "application/pdf" : "image/jpeg",
        100L,
        thumbnailContentType);
  }

  private Message createFileMessage(String suffix, FileAttachment attachment) {
    return Message.ofFile(new MessageId(uuid(suffix)), chatId, senderId, attachment);
  }

  private FileUploadCommand createUploadCommand(String fileName) {
    byte[] content = "test file content".getBytes(StandardCharsets.UTF_8);

    return new FileUploadCommand(
        new ByteArrayInputStream(content), fileName, "application/octet-stream", content.length);
  }

  private UUID uuid(String value) {
    return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
  }
}
