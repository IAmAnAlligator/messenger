package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.ChatJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.FileAttachmentJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.MessageJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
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
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MessagePersistenceMapperTest {

  private static final UUID CHAT_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID MESSAGE_UUID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final UUID USER_UUID = UUID.fromString("30000000-0000-0000-0000-000000000001");

  private static final UUID ATTACHMENT_UUID =
      UUID.fromString("40000000-0000-0000-0000-000000000001");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final Instant ATTACHMENT_CREATED_AT = Instant.parse("2026-01-01T09:00:00Z");

  private static final String USERNAME = "Alex";
  private static final String HANDLE = "abc1234";
  private static final String EMAIL = "alex@example.com";
  private static final String PASSWORD_HASH = "encoded-password-hash";

  private static final String CONTENT = "Hello!";
  private static final String ENCRYPTED_CONTENT = "encrypted-content";

  private static final String ORIGINAL_FILE_NAME = "photo.png";
  private static final String STORAGE_FILE_NAME = "encrypted-file.bin";
  private static final String CONTENT_TYPE = "image/png";
  private static final String THUMBNAIL_CONTENT_TYPE = "image/jpeg";

  private static final long FILE_SIZE = 1024L;

  @Mock private MessageEncryptionPort messageEncryptionPort;

  private MessagePersistenceMapper mapper;

  @BeforeEach
  void setUp() {
    HandlePersistenceMapper handleMapper = new HandlePersistenceMapper();
    UsernamePersistenceMapper usernameMapper = new UsernamePersistenceMapper();
    EmailPersistenceMapper emailMapper = new EmailPersistenceMapper();

    UserPersistenceMapper userMapper =
        new UserPersistenceMapper(handleMapper, usernameMapper, emailMapper);

    mapper =
        new MessagePersistenceMapper(
            new FileAttachmentPersistenceMapper(), userMapper, messageEncryptionPort);
  }

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));

    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void toDomainShouldMapTextMessageAndDecryptContent() {
    ChatJpaEntity chat = createChatEntity();
    UserJpaEntity sender = createUserEntity();

    MessageJpaEntity entity =
        new MessageJpaEntity(
            MESSAGE_UUID, chat, sender, ENCRYPTED_CONTENT, CREATED_AT, MessageType.TEXT, null);

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(CONTENT);

    Message result = mapper.toDomain(entity);

    assertEquals(new MessageId(MESSAGE_UUID), result.getId());
    assertEquals(new ChatId(CHAT_UUID), result.getChatId());
    assertEquals(new UserId(USER_UUID), result.getSenderId());
    assertEquals(CONTENT, result.getContent());
    assertEquals(CREATED_AT, result.getCreatedAt());
    assertEquals(MessageType.TEXT, result.getType());
    assertNull(result.getAttachment());

    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);
  }

  @Test
  void toDomainShouldMapFileMessageWithoutDecryptingContent() {
    ChatJpaEntity chat = createChatEntity();
    UserJpaEntity sender = createUserEntity();
    FileAttachmentJpaEntity attachment = createAttachmentEntity();

    MessageJpaEntity entity =
        new MessageJpaEntity(
            MESSAGE_UUID, chat, sender, null, CREATED_AT, MessageType.FILE, attachment);

    Message result = mapper.toDomain(entity);

    assertEquals(new MessageId(MESSAGE_UUID), result.getId());
    assertEquals(new ChatId(CHAT_UUID), result.getChatId());
    assertEquals(new UserId(USER_UUID), result.getSenderId());
    assertNull(result.getContent());
    assertEquals(CREATED_AT, result.getCreatedAt());
    assertEquals(MessageType.FILE, result.getType());

    assertNotNull(result.getAttachment());
    assertEquals(new FileAttachmentId(ATTACHMENT_UUID), result.getAttachment().getId());
    assertEquals(ORIGINAL_FILE_NAME, result.getAttachment().getOriginalFileName());
    assertEquals(STORAGE_FILE_NAME, result.getAttachment().getStorageFileName());
    assertEquals(CONTENT_TYPE, result.getAttachment().getContentType());
    assertEquals(FILE_SIZE, result.getAttachment().getSize());
    assertEquals(THUMBNAIL_CONTENT_TYPE, result.getAttachment().getThumbnailContentType());
    assertEquals(ATTACHMENT_CREATED_AT, result.getAttachment().getCreatedAt());

    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void toEntityShouldReturnNullWhenMessageIsNull() {
    assertNull(mapper.toEntity(null, null, null));

    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void toEntityShouldMapTextMessageAndEncryptContent() {
    ChatJpaEntity chat = createChatEntity();
    UserJpaEntity sender = createUserEntity();

    Message message =
        Message.reconstitute(
            new MessageId(MESSAGE_UUID),
            new ChatId(CHAT_UUID),
            new UserId(USER_UUID),
            CONTENT,
            CREATED_AT,
            MessageType.TEXT,
            null);

    when(messageEncryptionPort.encrypt(CONTENT)).thenReturn(ENCRYPTED_CONTENT);

    MessageJpaEntity result = mapper.toEntity(message, chat, sender);

    assertEquals(MESSAGE_UUID, result.getId());
    assertSame(chat, result.getChat());
    assertSame(sender, result.getSender());
    assertEquals(ENCRYPTED_CONTENT, result.getEncryptedContent());
    assertEquals(CREATED_AT, result.getCreatedAt());
    assertEquals(MessageType.TEXT, result.getType());
    assertNull(result.getAttachment());

    verify(messageEncryptionPort).encrypt(CONTENT);
  }

  @Test
  void toEntityShouldMapFileMessageWithoutEncryptingContent() {
    ChatJpaEntity chat = createChatEntity();
    UserJpaEntity sender = createUserEntity();

    FileAttachment attachment = createAttachment();

    Message message =
        Message.reconstitute(
            new MessageId(MESSAGE_UUID),
            new ChatId(CHAT_UUID),
            new UserId(USER_UUID),
            null,
            CREATED_AT,
            MessageType.FILE,
            attachment);

    MessageJpaEntity result = mapper.toEntity(message, chat, sender);

    assertEquals(MESSAGE_UUID, result.getId());
    assertSame(chat, result.getChat());
    assertSame(sender, result.getSender());
    assertNull(result.getEncryptedContent());
    assertEquals(CREATED_AT, result.getCreatedAt());
    assertEquals(MessageType.FILE, result.getType());

    assertNotNull(result.getAttachment());
    assertEquals(ATTACHMENT_UUID, result.getAttachment().getId());
    assertEquals(ORIGINAL_FILE_NAME, result.getAttachment().getOriginalFileName());
    assertEquals(STORAGE_FILE_NAME, result.getAttachment().getStorageFileName());
    assertEquals(CONTENT_TYPE, result.getAttachment().getContentType());
    assertEquals(FILE_SIZE, result.getAttachment().getSize());
    assertEquals(THUMBNAIL_CONTENT_TYPE, result.getAttachment().getThumbnailContentType());
    assertEquals(ATTACHMENT_CREATED_AT, result.getAttachment().getCreatedAt());

    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void toMessageWithSenderShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toMessageWithSender(null));

    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void toMessageWithSenderShouldMapMessageAndSender() {
    ChatJpaEntity chat = createChatEntity();
    UserJpaEntity sender = createUserEntity();

    MessageJpaEntity entity =
        new MessageJpaEntity(
            MESSAGE_UUID, chat, sender, ENCRYPTED_CONTENT, CREATED_AT, MessageType.TEXT, null);

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(CONTENT);

    MessageWithSender result = mapper.toMessageWithSender(entity);

    assertNotNull(result);

    Message message = result.message();
    assertEquals(new MessageId(MESSAGE_UUID), message.getId());
    assertEquals(new ChatId(CHAT_UUID), message.getChatId());
    assertEquals(new UserId(USER_UUID), message.getSenderId());
    assertEquals(CONTENT, message.getContent());
    assertEquals(CREATED_AT, message.getCreatedAt());
    assertEquals(MessageType.TEXT, message.getType());

    User mappedSender = result.sender();

    assertEquals(new UserId(USER_UUID), mappedSender.getId());
    assertEquals(USERNAME, mappedSender.getUsername().getValue());
    assertEquals(HANDLE, mappedSender.getHandle().getValue());
    assertEquals(EMAIL, mappedSender.getEmail().getValue());
    assertEquals(PASSWORD_HASH, mappedSender.getPasswordHash().getValue());
    assertEquals(Role.USER, mappedSender.getRole());
    assertEquals(CREATED_AT, mappedSender.getCreatedAt());

    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);
  }

  private ChatJpaEntity createChatEntity() {
    return new ChatJpaEntity(CHAT_UUID, null, ChatType.GROUP, CREATED_AT, null, null);
  }

  private UserJpaEntity createUserEntity() {
    return new UserJpaEntity(
        USER_UUID,
        new HandleJpaEntity(HANDLE),
        new UsernameJpaEntity(USERNAME),
        new EmailJpaEntity(EMAIL),
        new PasswordJpaEntity(PASSWORD_HASH),
        Role.USER,
        CREATED_AT);
  }

  private FileAttachmentJpaEntity createAttachmentEntity() {
    return new FileAttachmentJpaEntity(
        ATTACHMENT_UUID,
        ORIGINAL_FILE_NAME,
        STORAGE_FILE_NAME,
        CONTENT_TYPE,
        FILE_SIZE,
        THUMBNAIL_CONTENT_TYPE,
        ATTACHMENT_CREATED_AT);
  }

  private FileAttachment createAttachment() {
    return FileAttachment.reconstitute(
        new FileAttachmentId(ATTACHMENT_UUID),
        ORIGINAL_FILE_NAME,
        STORAGE_FILE_NAME,
        CONTENT_TYPE,
        FILE_SIZE,
        THUMBNAIL_CONTENT_TYPE,
        ATTACHMENT_CREATED_AT);
  }
}
