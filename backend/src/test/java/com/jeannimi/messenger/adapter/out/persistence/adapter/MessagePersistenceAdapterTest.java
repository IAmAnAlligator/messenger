package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.adapter.out.persistence.entity.ChatJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.FileAttachmentJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.MessageJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.EmailPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.FileAttachmentPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.HandlePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.LastMessagePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.MessagePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UserPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UsernamePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.projection.LastMessageProjection;
import com.jeannimi.messenger.adapter.out.persistence.projection.LastMessageStatusProjection;
import com.jeannimi.messenger.adapter.out.persistence.projection.UnreadCountProjection;
import com.jeannimi.messenger.adapter.out.persistence.repository.ChatJpaRepository;
import com.jeannimi.messenger.adapter.out.persistence.repository.MessageJpaRepository;
import com.jeannimi.messenger.adapter.out.persistence.repository.UserJpaRepository;
import com.jeannimi.messenger.application.chat.dto.LastMessageStatus;
import com.jeannimi.messenger.application.message.dto.ChatListData;
import com.jeannimi.messenger.application.message.dto.MessageWithSender;
import com.jeannimi.messenger.application.port.out.security.MessageEncryptionPort;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.message.FileAttachment;
import com.jeannimi.messenger.domain.message.FileAttachmentId;
import com.jeannimi.messenger.domain.message.Message;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.message.MessageType;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class MessagePersistenceAdapterTest {

  private static final UUID CHAT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final UUID SECOND_CHAT_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000002");

  private static final UUID USER_UUID = UUID.fromString("00000000-0000-0000-0000-000000000003");

  private static final UUID MESSAGE_UUID = UUID.fromString("00000000-0000-0000-0000-000000000004");

  private static final UUID SECOND_MESSAGE_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000005");

  private static final UUID FILE_ATTACHMENT_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000006");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final String MESSAGE_CONTENT = "Hello, world!";
  private static final String ENCRYPTED_CONTENT = "encrypted-content";

  @Mock private MessageJpaRepository messageJpaRepository;

  @Mock private ChatJpaRepository chatJpaRepository;

  @Mock private UserJpaRepository userJpaRepository;

  @Mock private MessageEncryptionPort messageEncryptionPort;

  private FileAttachmentPersistenceMapper fileAttachmentPersistenceMapper;
  private UserPersistenceMapper userPersistenceMapper;
  private MessagePersistenceMapper messagePersistenceMapper;
  private LastMessagePersistenceMapper lastMessagePersistenceMapper;

  private MessagePersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    fileAttachmentPersistenceMapper = new FileAttachmentPersistenceMapper();

    userPersistenceMapper =
        new UserPersistenceMapper(
            new HandlePersistenceMapper(),
            new UsernamePersistenceMapper(),
            new EmailPersistenceMapper());

    messagePersistenceMapper =
        new MessagePersistenceMapper(
            fileAttachmentPersistenceMapper, userPersistenceMapper, messageEncryptionPort);

    lastMessagePersistenceMapper = new LastMessagePersistenceMapper(messageEncryptionPort);

    adapter =
        new MessagePersistenceAdapter(
            messageJpaRepository,
            chatJpaRepository,
            userJpaRepository,
            messagePersistenceMapper,
            fileAttachmentPersistenceMapper,
            lastMessagePersistenceMapper);
  }

  @Test
  void shouldReturnEmptyChatListDataWhenChatIdsAreEmpty() {
    List<ChatListData> result = adapter.findChatListData(new UserId(USER_UUID), List.of());

    assertThat(result).isEmpty();

    verifyNoInteractions(
        messageJpaRepository, chatJpaRepository, userJpaRepository, messageEncryptionPort);
  }

  @Test
  void shouldFindChatListData() {
    ChatId chatId = new ChatId(CHAT_UUID);
    UserId userId = new UserId(USER_UUID);

    LastMessageProjection lastMessage =
        createLastMessageProjection(
            CHAT_UUID,
            MESSAGE_UUID,
            USER_UUID,
            "usr0001",
            "User One",
            Role.USER.name(),
            ENCRYPTED_CONTENT,
            CREATED_AT,
            "image/png");

    UnreadCountProjection unreadCount = createUnreadCountProjection(CHAT_UUID, 5L);

    LastMessageStatusProjection status = createLastMessageStatusProjection(CHAT_UUID, "READ");

    when(messageJpaRepository.findLastMessagesByChatIds(List.of(CHAT_UUID)))
        .thenReturn(List.of(lastMessage));

    when(messageJpaRepository.findUnreadCounts(USER_UUID, List.of(CHAT_UUID)))
        .thenReturn(List.of(unreadCount));

    when(messageJpaRepository.findLastMessageStatuses(USER_UUID, List.of(CHAT_UUID)))
        .thenReturn(List.of(status));

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(MESSAGE_CONTENT);

    List<ChatListData> result = adapter.findChatListData(userId, List.of(chatId));

    assertThat(result).hasSize(1);

    ChatListData data = result.get(0);

    assertThat(data.chatId()).isEqualTo(chatId);
    assertThat(data.unreadCount()).isEqualTo(5L);
    assertThat(data.lastMessageStatus()).isEqualTo(LastMessageStatus.READ);

    assertThat(data.lastMessage()).isNotNull();
    assertThat(data.lastMessage().id()).isEqualTo(new MessageId(MESSAGE_UUID));
    assertThat(data.lastMessage().content()).isEqualTo(MESSAGE_CONTENT);
    assertThat(data.lastMessage().createdAt()).isEqualTo(CREATED_AT);

    assertThat(data.lastMessage().sender().id()).isEqualTo(userId);
    assertThat(data.lastMessage().sender().handle()).isEqualTo("usr0001");
    assertThat(data.lastMessage().sender().username()).isEqualTo("User One");
    assertThat(data.lastMessage().sender().role()).isEqualTo(Role.USER);

    assertThat(data.lastMessage().attachment()).isNotNull();
    assertThat(data.lastMessage().attachment().contentType()).isEqualTo("image/png");

    verify(messageJpaRepository).findLastMessagesByChatIds(List.of(CHAT_UUID));
    verify(messageJpaRepository).findUnreadCounts(USER_UUID, List.of(CHAT_UUID));
    verify(messageJpaRepository).findLastMessageStatuses(USER_UUID, List.of(CHAT_UUID));
    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);

    verifyNoMoreInteractions(
        messageJpaRepository, chatJpaRepository, userJpaRepository, messageEncryptionPort);
  }

  @Test
  void shouldUseDefaultValuesWhenChatListProjectionsAreMissing() {
    ChatId chatId = new ChatId(CHAT_UUID);

    when(messageJpaRepository.findLastMessagesByChatIds(List.of(CHAT_UUID))).thenReturn(List.of());

    when(messageJpaRepository.findUnreadCounts(USER_UUID, List.of(CHAT_UUID)))
        .thenReturn(List.of());

    when(messageJpaRepository.findLastMessageStatuses(USER_UUID, List.of(CHAT_UUID)))
        .thenReturn(List.of());

    List<ChatListData> result = adapter.findChatListData(new UserId(USER_UUID), List.of(chatId));

    assertThat(result).hasSize(1);

    ChatListData data = result.get(0);

    assertThat(data.chatId()).isEqualTo(chatId);
    assertThat(data.lastMessage()).isNull();
    assertThat(data.unreadCount()).isZero();
    assertThat(data.lastMessageStatus()).isEqualTo(LastMessageStatus.NONE);

    verify(messageJpaRepository).findLastMessagesByChatIds(List.of(CHAT_UUID));
    verify(messageJpaRepository).findUnreadCounts(USER_UUID, List.of(CHAT_UUID));
    verify(messageJpaRepository).findLastMessageStatuses(USER_UUID, List.of(CHAT_UUID));

    verifyNoMoreInteractions(
        messageJpaRepository, chatJpaRepository, userJpaRepository, messageEncryptionPort);
  }

  @Test
  void shouldPreserveChatIdsOrderWhenFindingChatListData() {
    ChatId firstChatId = new ChatId(CHAT_UUID);
    ChatId secondChatId = new ChatId(SECOND_CHAT_UUID);

    when(messageJpaRepository.findLastMessagesByChatIds(List.of(CHAT_UUID, SECOND_CHAT_UUID)))
        .thenReturn(List.of());

    when(messageJpaRepository.findUnreadCounts(USER_UUID, List.of(CHAT_UUID, SECOND_CHAT_UUID)))
        .thenReturn(List.of());

    when(messageJpaRepository.findLastMessageStatuses(
            USER_UUID, List.of(CHAT_UUID, SECOND_CHAT_UUID)))
        .thenReturn(List.of());

    List<ChatListData> result =
        adapter.findChatListData(new UserId(USER_UUID), List.of(firstChatId, secondChatId));

    assertThat(result).extracting(ChatListData::chatId).containsExactly(firstChatId, secondChatId);
  }

  @Test
  void shouldFindAttachmentsByChatId() {
    FileAttachmentJpaEntity firstEntity = createFileAttachmentEntity(FILE_ATTACHMENT_UUID);

    FileAttachmentJpaEntity secondEntity = createFileAttachmentEntity(SECOND_MESSAGE_UUID);

    when(messageJpaRepository.findAttachmentsByChatId(CHAT_UUID))
        .thenReturn(List.of(firstEntity, secondEntity));

    List<FileAttachment> result = adapter.findAttachmentsByChatId(new ChatId(CHAT_UUID));

    assertThat(result).hasSize(2);

    assertThat(result.get(0).getId()).isEqualTo(new FileAttachmentId(FILE_ATTACHMENT_UUID));
    assertThat(result.get(0).getOriginalFileName()).isEqualTo("document.pdf");
    assertThat(result.get(0).getStorageFileName()).isEqualTo("encrypted-file");

    assertThat(result.get(1).getId()).isEqualTo(new FileAttachmentId(SECOND_MESSAGE_UUID));

    verify(messageJpaRepository).findAttachmentsByChatId(CHAT_UUID);
    verifyNoMoreInteractions(messageJpaRepository);
  }

  @Test
  void shouldReturnEmptyListWhenNoAttachmentsExist() {
    when(messageJpaRepository.findAttachmentsByChatId(CHAT_UUID)).thenReturn(List.of());

    List<FileAttachment> result = adapter.findAttachmentsByChatId(new ChatId(CHAT_UUID));

    assertThat(result).isEmpty();

    verify(messageJpaRepository).findAttachmentsByChatId(CHAT_UUID);
    verifyNoMoreInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenFindingAttachmentsWithNullChatId() {
    assertThatThrownBy(() -> adapter.findAttachmentsByChatId(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chatId");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldFindMessageByIdAndChatId() {
    MessageJpaEntity entity = createTextMessageEntity();

    when(messageJpaRepository.findByIdAndChatId(MESSAGE_UUID, CHAT_UUID))
        .thenReturn(Optional.of(entity));

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(MESSAGE_CONTENT);

    Optional<MessageWithSender> result =
        adapter.findByIdAndChatId(new MessageId(MESSAGE_UUID), new ChatId(CHAT_UUID));

    assertThat(result).isPresent();

    MessageWithSender messageWithSender = result.orElseThrow();

    assertThat(messageWithSender.message().getId()).isEqualTo(new MessageId(MESSAGE_UUID));
    assertThat(messageWithSender.message().getChatId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(messageWithSender.message().getSenderId()).isEqualTo(new UserId(USER_UUID));
    assertThat(messageWithSender.message().getContent()).isEqualTo(MESSAGE_CONTENT);

    assertThat(messageWithSender.sender().getId()).isEqualTo(new UserId(USER_UUID));
    assertThat(messageWithSender.sender().getHandle().getValue()).isEqualTo("usr0001");

    verify(messageJpaRepository).findByIdAndChatId(MESSAGE_UUID, CHAT_UUID);
    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);
    verifyNoMoreInteractions(messageJpaRepository, messageEncryptionPort);
  }

  @Test
  void shouldReturnEmptyWhenMessageDoesNotExist() {
    when(messageJpaRepository.findByIdAndChatId(MESSAGE_UUID, CHAT_UUID))
        .thenReturn(Optional.empty());

    Optional<MessageWithSender> result =
        adapter.findByIdAndChatId(new MessageId(MESSAGE_UUID), new ChatId(CHAT_UUID));

    assertThat(result).isEmpty();

    verify(messageJpaRepository).findByIdAndChatId(MESSAGE_UUID, CHAT_UUID);
    verifyNoMoreInteractions(messageJpaRepository);
    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void shouldThrowWhenFindingMessageWithNullMessageId() {
    assertThatThrownBy(() -> adapter.findByIdAndChatId(null, new ChatId(CHAT_UUID)))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("messageId");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenFindingMessageWithNullChatId() {
    assertThatThrownBy(() -> adapter.findByIdAndChatId(new MessageId(MESSAGE_UUID), null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chatId");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldFindMessagesWithSenderByChatId() {
    MessageJpaEntity firstEntity = createTextMessageEntity();
    MessageJpaEntity secondEntity =
        createMessageEntity(SECOND_MESSAGE_UUID, "second-encrypted-content");

    when(messageJpaRepository.findWithSenderByChatId(CHAT_UUID, PageRequest.of(0, 20)))
        .thenReturn(List.of(firstEntity, secondEntity));

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(MESSAGE_CONTENT);
    when(messageEncryptionPort.decrypt("second-encrypted-content")).thenReturn("Second message");

    List<MessageWithSender> result = adapter.findWithSenderByChatId(new ChatId(CHAT_UUID), 20);

    assertThat(result).hasSize(2);

    assertThat(result.get(0).message().getId()).isEqualTo(new MessageId(MESSAGE_UUID));
    assertThat(result.get(0).message().getContent()).isEqualTo(MESSAGE_CONTENT);

    assertThat(result.get(1).message().getId()).isEqualTo(new MessageId(SECOND_MESSAGE_UUID));
    assertThat(result.get(1).message().getContent()).isEqualTo("Second message");

    assertThat(result)
        .allSatisfy(item -> assertThat(item.sender().getId()).isEqualTo(new UserId(USER_UUID)));

    verify(messageJpaRepository).findWithSenderByChatId(CHAT_UUID, PageRequest.of(0, 20));
    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);
    verify(messageEncryptionPort).decrypt("second-encrypted-content");

    verifyNoMoreInteractions(messageJpaRepository, messageEncryptionPort);
  }

  @Test
  void shouldReturnEmptyMessagesWhenChatHasNoMessages() {
    when(messageJpaRepository.findWithSenderByChatId(CHAT_UUID, PageRequest.of(0, 20)))
        .thenReturn(List.of());

    List<MessageWithSender> result = adapter.findWithSenderByChatId(new ChatId(CHAT_UUID), 20);

    assertThat(result).isEmpty();

    verify(messageJpaRepository).findWithSenderByChatId(CHAT_UUID, PageRequest.of(0, 20));
    verifyNoMoreInteractions(messageJpaRepository);
    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void shouldThrowWhenFindingMessagesWithNullChatId() {
    assertThatThrownBy(() -> adapter.findWithSenderByChatId(null, 20))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chatId");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldFindMessagesWithSenderByChatIdAndCursor() {
    MessageJpaEntity entity = createTextMessageEntity();

    when(messageJpaRepository.findWithSenderByChatIdAndCursor(
            CHAT_UUID, CREATED_AT, MESSAGE_UUID, PageRequest.of(0, 10)))
        .thenReturn(List.of(entity));

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(MESSAGE_CONTENT);

    List<MessageWithSender> result =
        adapter.findWithSenderByChatIdAndCursor(
            new ChatId(CHAT_UUID), CREATED_AT, new MessageId(MESSAGE_UUID), 10);

    assertThat(result).hasSize(1);
    assertThat(result.get(0).message().getId()).isEqualTo(new MessageId(MESSAGE_UUID));
    assertThat(result.get(0).message().getContent()).isEqualTo(MESSAGE_CONTENT);

    verify(messageJpaRepository)
        .findWithSenderByChatIdAndCursor(
            CHAT_UUID, CREATED_AT, MESSAGE_UUID, PageRequest.of(0, 10));

    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);
    verifyNoMoreInteractions(messageJpaRepository, messageEncryptionPort);
  }

  @Test
  void shouldReturnEmptyMessagesWhenCursorHasNoResults() {
    when(messageJpaRepository.findWithSenderByChatIdAndCursor(
            CHAT_UUID, CREATED_AT, MESSAGE_UUID, PageRequest.of(0, 10)))
        .thenReturn(List.of());

    List<MessageWithSender> result =
        adapter.findWithSenderByChatIdAndCursor(
            new ChatId(CHAT_UUID), CREATED_AT, new MessageId(MESSAGE_UUID), 10);

    assertThat(result).isEmpty();

    verify(messageJpaRepository)
        .findWithSenderByChatIdAndCursor(
            CHAT_UUID, CREATED_AT, MESSAGE_UUID, PageRequest.of(0, 10));

    verifyNoMoreInteractions(messageJpaRepository);
    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void shouldThrowWhenFindingMessagesWithCursorAndNullChatId() {
    assertThatThrownBy(
            () ->
                adapter.findWithSenderByChatIdAndCursor(
                    null, CREATED_AT, new MessageId(MESSAGE_UUID), 10))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chatId");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenFindingMessagesWithCursorAndNullCreatedAt() {
    assertThatThrownBy(
            () ->
                adapter.findWithSenderByChatIdAndCursor(
                    new ChatId(CHAT_UUID), null, new MessageId(MESSAGE_UUID), 10))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("createdAt");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenFindingMessagesWithCursorAndNullMessageId() {
    assertThatThrownBy(
            () ->
                adapter.findWithSenderByChatIdAndCursor(
                    new ChatId(CHAT_UUID), CREATED_AT, null, 10))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("id");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldDeleteMessagesByChatId() {
    when(messageJpaRepository.deleteByChatId(CHAT_UUID)).thenReturn(3);

    int result = adapter.deleteByChatId(new ChatId(CHAT_UUID));

    assertThat(result).isEqualTo(3);

    verify(messageJpaRepository).deleteByChatId(CHAT_UUID);
    verifyNoMoreInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenDeletingMessagesWithNullChatId() {
    assertThatThrownBy(() -> adapter.deleteByChatId(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chatId");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldSaveMessage() {
    Message message = createTextMessage();

    ChatJpaEntity chatEntity = createChatEntity();
    UserJpaEntity senderEntity = createUserEntity();

    when(chatJpaRepository.getReferenceById(CHAT_UUID)).thenReturn(chatEntity);

    when(userJpaRepository.getReferenceById(USER_UUID)).thenReturn(senderEntity);

    when(messageEncryptionPort.encrypt(MESSAGE_CONTENT)).thenReturn(ENCRYPTED_CONTENT);

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(MESSAGE_CONTENT);

    when(messageJpaRepository.save(any(MessageJpaEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    Message result = adapter.save(message);

    assertThat(result).isNotNull();
    assertThat(result.getId()).isEqualTo(new MessageId(MESSAGE_UUID));
    assertThat(result.getChatId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.getSenderId()).isEqualTo(new UserId(USER_UUID));
    assertThat(result.getContent()).isEqualTo(MESSAGE_CONTENT);
    assertThat(result.getType()).isEqualTo(MessageType.TEXT);
    assertThat(result.getAttachment()).isNull();

    verify(chatJpaRepository).getReferenceById(CHAT_UUID);
    verify(userJpaRepository).getReferenceById(USER_UUID);

    verify(messageEncryptionPort).encrypt(MESSAGE_CONTENT);
    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);

    verify(messageJpaRepository)
        .save(
            argThat(
                entity ->
                    entity.getId().equals(MESSAGE_UUID)
                        && entity.getChat() == chatEntity
                        && entity.getSender() == senderEntity
                        && entity.getEncryptedContent().equals(ENCRYPTED_CONTENT)
                        && entity.getType() == MessageType.TEXT
                        && entity.getAttachment() == null));

    verifyNoMoreInteractions(
        chatJpaRepository, userJpaRepository, messageJpaRepository, messageEncryptionPort);
  }

  @Test
  void shouldSaveFileMessage() {
    FileAttachment attachment = createFileAttachment();

    Message message =
        Message.reconstitute(
            new MessageId(MESSAGE_UUID),
            new ChatId(CHAT_UUID),
            new UserId(USER_UUID),
            null,
            CREATED_AT,
            MessageType.FILE,
            attachment);

    ChatJpaEntity chatEntity = createChatEntity();
    UserJpaEntity senderEntity = createUserEntity();

    when(chatJpaRepository.getReferenceById(CHAT_UUID)).thenReturn(chatEntity);

    when(userJpaRepository.getReferenceById(USER_UUID)).thenReturn(senderEntity);

    when(messageJpaRepository.save(any(MessageJpaEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    Message result = adapter.save(message);

    assertThat(result.getType()).isEqualTo(MessageType.FILE);
    assertThat(result.getContent()).isNull();
    assertThat(result.getAttachment()).isEqualTo(attachment);

    verify(chatJpaRepository).getReferenceById(CHAT_UUID);
    verify(userJpaRepository).getReferenceById(USER_UUID);

    verify(messageJpaRepository)
        .save(
            argThat(
                entity ->
                    entity.getType() == MessageType.FILE
                        && entity.getEncryptedContent() == null
                        && entity.getAttachment() != null
                        && entity.getAttachment().getId().equals(FILE_ATTACHMENT_UUID)));

    verifyNoMoreInteractions(chatJpaRepository, userJpaRepository, messageJpaRepository);

    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void shouldThrowWhenSavingNullMessage() {
    assertThatThrownBy(() -> adapter.save(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("message");

    verifyNoInteractions(
        chatJpaRepository, userJpaRepository, messageJpaRepository, messageEncryptionPort);
  }

  @Test
  void shouldDeleteMessage() {
    Message message = createTextMessage();

    adapter.delete(message);

    verify(messageJpaRepository).deleteById(MESSAGE_UUID);
    verifyNoMoreInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenDeletingNullMessage() {
    assertThatThrownBy(() -> adapter.delete(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("message");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldFindPreviousMessageId() {
    when(messageJpaRepository.findPreviousMessageIds(
            CHAT_UUID, CREATED_AT, MESSAGE_UUID, PageRequest.of(0, 1)))
        .thenReturn(List.of(SECOND_MESSAGE_UUID, FILE_ATTACHMENT_UUID));

    Optional<MessageId> result =
        adapter.findPreviousMessageId(
            new ChatId(CHAT_UUID), CREATED_AT, new MessageId(MESSAGE_UUID));

    assertThat(result).contains(new MessageId(SECOND_MESSAGE_UUID));

    verify(messageJpaRepository)
        .findPreviousMessageIds(CHAT_UUID, CREATED_AT, MESSAGE_UUID, PageRequest.of(0, 1));

    verifyNoMoreInteractions(messageJpaRepository);
  }

  @Test
  void shouldReturnEmptyWhenPreviousMessageDoesNotExist() {
    when(messageJpaRepository.findPreviousMessageIds(
            CHAT_UUID, CREATED_AT, MESSAGE_UUID, PageRequest.of(0, 1)))
        .thenReturn(List.of());

    Optional<MessageId> result =
        adapter.findPreviousMessageId(
            new ChatId(CHAT_UUID), CREATED_AT, new MessageId(MESSAGE_UUID));

    assertThat(result).isEmpty();

    verify(messageJpaRepository)
        .findPreviousMessageIds(CHAT_UUID, CREATED_AT, MESSAGE_UUID, PageRequest.of(0, 1));

    verifyNoMoreInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenFindingPreviousMessageWithNullChatId() {
    assertThatThrownBy(
            () -> adapter.findPreviousMessageId(null, CREATED_AT, new MessageId(MESSAGE_UUID)))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chatId");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenFindingPreviousMessageWithNullCreatedAt() {
    assertThatThrownBy(
            () ->
                adapter.findPreviousMessageId(
                    new ChatId(CHAT_UUID), null, new MessageId(MESSAGE_UUID)))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("createdAt");

    verifyNoInteractions(messageJpaRepository);
  }

  @Test
  void shouldThrowWhenFindingPreviousMessageWithNullMessageId() {
    assertThatThrownBy(() -> adapter.findPreviousMessageId(new ChatId(CHAT_UUID), CREATED_AT, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("messageId");

    verifyNoInteractions(messageJpaRepository);
  }

  private Message createTextMessage() {
    return Message.reconstitute(
        new MessageId(MESSAGE_UUID),
        new ChatId(CHAT_UUID),
        new UserId(USER_UUID),
        MESSAGE_CONTENT,
        CREATED_AT,
        MessageType.TEXT,
        null);
  }

  private MessageJpaEntity createTextMessageEntity() {
    return createMessageEntity(MESSAGE_UUID, ENCRYPTED_CONTENT);
  }

  private MessageJpaEntity createMessageEntity(UUID messageId, String encryptedContent) {
    return new MessageJpaEntity(
        messageId,
        createChatEntity(),
        createUserEntity(),
        encryptedContent,
        CREATED_AT,
        MessageType.TEXT,
        null);
  }

  private ChatJpaEntity createChatEntity() {
    return new ChatJpaEntity(CHAT_UUID, null, ChatType.GROUP, CREATED_AT, null, null);
  }

  private UserJpaEntity createUserEntity() {
    return new UserJpaEntity(
        USER_UUID,
        new HandleJpaEntity("usr0001"),
        new UsernameJpaEntity("User One"),
        new EmailJpaEntity("user@example.com"),
        new PasswordJpaEntity("password-hash"),
        Role.USER,
        CREATED_AT);
  }

  private FileAttachment createFileAttachment() {
    return FileAttachment.reconstitute(
        new FileAttachmentId(FILE_ATTACHMENT_UUID),
        "document.pdf",
        "encrypted-file",
        "application/pdf",
        1024L,
        null,
        CREATED_AT);
  }

  private FileAttachmentJpaEntity createFileAttachmentEntity(UUID id) {
    return new FileAttachmentJpaEntity(
        id, "document.pdf", "encrypted-file", "application/pdf", 1024L, null, CREATED_AT);
  }

  private LastMessageProjection createLastMessageProjection(
      UUID chatId,
      UUID messageId,
      UUID senderId,
      String senderHandle,
      String senderUsername,
      String senderRole,
      String encryptedContent,
      Instant createdAt,
      String attachmentContentType) {

    return new LastMessageProjection() {
      @Override
      public UUID getChatId() {
        return chatId;
      }

      @Override
      public UUID getMessageId() {
        return messageId;
      }

      @Override
      public UUID getSenderId() {
        return senderId;
      }

      @Override
      public String getSenderUsername() {
        return senderUsername;
      }

      @Override
      public String getSenderHandle() {
        return senderHandle;
      }

      @Override
      public String getSenderRole() {
        return senderRole;
      }

      @Override
      public String getEncryptedContent() {
        return encryptedContent;
      }

      @Override
      public Instant getCreatedAt() {
        return createdAt;
      }

      @Override
      public String getAttachmentContentType() {
        return attachmentContentType;
      }
    };
  }

  private UnreadCountProjection createUnreadCountProjection(UUID chatId, long unreadCount) {

    return new UnreadCountProjection() {
      @Override
      public UUID getChatId() {
        return chatId;
      }

      @Override
      public long getUnreadCount() {
        return unreadCount;
      }
    };
  }

  private LastMessageStatusProjection createLastMessageStatusProjection(
      UUID chatId, String status) {

    return new LastMessageStatusProjection() {
      @Override
      public UUID getChatId() {
        return chatId;
      }

      @Override
      public String getStatus() {
        return status;
      }
    };
  }
}
