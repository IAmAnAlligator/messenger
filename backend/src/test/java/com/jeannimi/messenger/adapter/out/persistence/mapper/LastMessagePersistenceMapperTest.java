package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.projection.LastMessageProjection;
import com.jeannimi.messenger.application.message.dto.LastMessageResult;
import com.jeannimi.messenger.application.port.out.security.MessageEncryptionPort;
import com.jeannimi.messenger.domain.user.Role;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LastMessagePersistenceMapperTest {

  private static final UUID CHAT_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID MESSAGE_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final UUID SENDER_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");

  private static final String USERNAME = "Alex";
  private static final String HANDLE = "abc1234";
  private static final String ROLE = Role.USER.name();

  private static final String ENCRYPTED_CONTENT = "encrypted-content";
  private static final String DECRYPTED_CONTENT = "Hello!";
  private static final String ATTACHMENT_CONTENT_TYPE = "image/png";

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  @Mock private MessageEncryptionPort messageEncryptionPort;

  @InjectMocks private LastMessagePersistenceMapper mapper;

  @Test
  void toResultShouldMapAllFields() {
    LastMessageProjection projection = createProjection(ENCRYPTED_CONTENT, ATTACHMENT_CONTENT_TYPE);

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(DECRYPTED_CONTENT);

    LastMessageResult result = mapper.toResult(projection);

    assertEquals(MESSAGE_ID, result.id().value());
    assertEquals(SENDER_ID, result.sender().id().value());
    assertEquals(USERNAME, result.sender().username());
    assertEquals(HANDLE, result.sender().handle());
    assertEquals(Role.USER, result.sender().role());
    assertEquals(DECRYPTED_CONTENT, result.content());
    assertEquals(CREATED_AT, result.createdAt());

    assertNotNull(result.attachment());
    assertEquals(ATTACHMENT_CONTENT_TYPE, result.attachment().contentType());

    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);
  }

  @Test
  void toResultShouldReturnNullContentWhenEncryptedContentIsNull() {
    LastMessageProjection projection = createProjection(null, null);

    LastMessageResult result = mapper.toResult(projection);

    assertNull(result.content());
    assertNull(result.attachment());

    verifyNoInteractions(messageEncryptionPort);
  }

  @Test
  void toResultShouldReturnNullAttachmentWhenContentTypeIsNull() {
    LastMessageProjection projection = createProjection(ENCRYPTED_CONTENT, null);

    when(messageEncryptionPort.decrypt(ENCRYPTED_CONTENT)).thenReturn(DECRYPTED_CONTENT);

    LastMessageResult result = mapper.toResult(projection);

    assertEquals(DECRYPTED_CONTENT, result.content());
    assertNull(result.attachment());

    verify(messageEncryptionPort).decrypt(ENCRYPTED_CONTENT);
  }

  @Test
  void toResultShouldReturnAttachmentWhenContentIsNull() {
    LastMessageProjection projection = createProjection(null, ATTACHMENT_CONTENT_TYPE);

    LastMessageResult result = mapper.toResult(projection);

    assertNull(result.content());
    assertNotNull(result.attachment());
    assertEquals(ATTACHMENT_CONTENT_TYPE, result.attachment().contentType());

    verifyNoInteractions(messageEncryptionPort);
  }

  private LastMessageProjection createProjection(
      String encryptedContent, String attachmentContentType) {

    return new LastMessageProjection() {
      @Override
      public UUID getChatId() {
        return CHAT_ID;
      }

      @Override
      public UUID getMessageId() {
        return MESSAGE_ID;
      }

      @Override
      public UUID getSenderId() {
        return SENDER_ID;
      }

      @Override
      public String getSenderUsername() {
        return USERNAME;
      }

      @Override
      public String getSenderHandle() {
        return HANDLE;
      }

      @Override
      public String getSenderRole() {
        return ROLE;
      }

      @Override
      public String getEncryptedContent() {
        return encryptedContent;
      }

      @Override
      public Instant getCreatedAt() {
        return CREATED_AT;
      }

      @Override
      public String getAttachmentContentType() {
        return attachmentContentType;
      }
    };
  }
}
