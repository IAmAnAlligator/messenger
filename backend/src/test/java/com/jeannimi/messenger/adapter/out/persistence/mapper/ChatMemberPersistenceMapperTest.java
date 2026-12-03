package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.ChatMemberJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.domain.chat.ChatMember;
import com.jeannimi.messenger.domain.chat.ChatMemberId;
import com.jeannimi.messenger.domain.chat.ChatRole;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.User;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatMemberPersistenceMapperTest {

  private static final UUID MEMBER_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID MESSAGE_UUID = UUID.fromString("20000000-0000-0000-0000-000000000002");

  private static final Instant JOINED_AT = Instant.parse("2026-01-01T12:00:00Z");

  // убрать моки
  @Mock private UserPersistenceMapper userPersistenceMapper;

  @InjectMocks private ChatMemberPersistenceMapper mapper;

  private ChatMemberJpaEntity entity;
  private UserJpaEntity userEntity;
  private User user;
  private MessageId messageId;

  @BeforeEach
  void setUp() {
    entity = mock(ChatMemberJpaEntity.class);
    userEntity = mock(UserJpaEntity.class);
    user = mock(User.class);
    messageId = new MessageId(MESSAGE_UUID);
  }

  @Test
  void shouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));

    verifyNoInteractions(userPersistenceMapper);
  }

  @Test
  void shouldMapEntityToDomainWithLastReadMessageId() {
    when(entity.getId()).thenReturn(MEMBER_UUID);
    when(entity.getUser()).thenReturn(userEntity);
    when(entity.getRole()).thenReturn(ChatRole.MEMBER);
    when(entity.getJoinedAt()).thenReturn(JOINED_AT);
    when(entity.getLastReadMessageId()).thenReturn(MESSAGE_UUID);
    when(userPersistenceMapper.toDomain(userEntity)).thenReturn(user);

    ChatMember result = mapper.toDomain(entity);

    assertEquals(new ChatMemberId(MEMBER_UUID), result.getId());
    assertSame(user, result.getUser());
    assertEquals(ChatRole.MEMBER, result.getRole());
    assertEquals(JOINED_AT, result.getJoinedAt());
    assertEquals(messageId, result.getLastReadMessageId());

    verify(userPersistenceMapper).toDomain(userEntity);
  }

  @Test
  void shouldMapEntityToDomainWithoutLastReadMessageId() {
    when(entity.getId()).thenReturn(MEMBER_UUID);
    when(entity.getUser()).thenReturn(userEntity);
    when(entity.getRole()).thenReturn(ChatRole.MEMBER);
    when(entity.getJoinedAt()).thenReturn(JOINED_AT);
    when(entity.getLastReadMessageId()).thenReturn(null);
    when(userPersistenceMapper.toDomain(userEntity)).thenReturn(user);

    ChatMember result = mapper.toDomain(entity);

    assertEquals(new ChatMemberId(MEMBER_UUID), result.getId());
    assertSame(user, result.getUser());
    assertEquals(ChatRole.MEMBER, result.getRole());
    assertEquals(JOINED_AT, result.getJoinedAt());
    assertNull(result.getLastReadMessageId());

    verify(userPersistenceMapper).toDomain(userEntity);
  }

  @Test
  void shouldThrowExceptionWhenEntityHasNullUser() {
    when(entity.getId()).thenReturn(MEMBER_UUID);
    when(entity.getUser()).thenReturn(null);
    when(entity.getRole()).thenReturn(ChatRole.MEMBER);
    when(entity.getJoinedAt()).thenReturn(JOINED_AT);
    when(entity.getLastReadMessageId()).thenReturn(null);

    when(userPersistenceMapper.toDomain(null)).thenReturn(null);

    assertThrows(NullPointerException.class, () -> mapper.toDomain(entity));

    verify(userPersistenceMapper).toDomain(null);
  }

  @Test
  void shouldReturnNullWhenMemberIsNull() {
    assertNull(mapper.toEntity(null, userEntity));

    verifyNoInteractions(userPersistenceMapper);
  }

  @Test
  void shouldThrowExceptionWhenUserIsNull() {
    ChatMember member = createMember(messageId);

    assertThrows(NullPointerException.class, () -> mapper.toEntity(member, null));

    verifyNoInteractions(userPersistenceMapper);
  }

  @Test
  void shouldMapMemberToEntityWithLastReadMessageId() {
    ChatMember member = createMember(messageId);

    java.util.List<Object> constructorArguments = new java.util.ArrayList<>();

    try (MockedConstruction<ChatMemberJpaEntity> construction =
        mockConstruction(
            ChatMemberJpaEntity.class,
            (mock, context) -> constructorArguments.addAll(context.arguments()))) {

      ChatMemberJpaEntity result = mapper.toEntity(member, userEntity);

      assertEquals(1, construction.constructed().size());
      assertSame(construction.constructed().get(0), result);

      assertEquals(MEMBER_UUID, constructorArguments.get(0));
      assertSame(userEntity, constructorArguments.get(1));
      assertEquals(ChatRole.MEMBER, constructorArguments.get(2));
      assertEquals(JOINED_AT, constructorArguments.get(3));
      assertEquals(MESSAGE_UUID, constructorArguments.get(4));
    }
  }

  @Test
  void shouldMapMemberToEntityWithoutLastReadMessageId() {
    ChatMember member = createMember(null);

    java.util.List<Object> constructorArguments = new java.util.ArrayList<>();

    try (MockedConstruction<ChatMemberJpaEntity> construction =
        mockConstruction(
            ChatMemberJpaEntity.class,
            (mock, context) -> constructorArguments.addAll(context.arguments()))) {

      ChatMemberJpaEntity result = mapper.toEntity(member, userEntity);

      assertEquals(1, construction.constructed().size());
      assertSame(construction.constructed().get(0), result);

      assertEquals(MEMBER_UUID, constructorArguments.get(0));
      assertSame(userEntity, constructorArguments.get(1));
      assertEquals(ChatRole.MEMBER, constructorArguments.get(2));
      assertEquals(JOINED_AT, constructorArguments.get(3));
      assertNull(constructorArguments.get(4));
    }
  }

  @Test
  void shouldUpdateEntityWithLastReadMessageId() {
    ChatMember member = createMember(messageId);

    mapper.updateEntity(member, entity);

    verify(entity).updateLastReadMessageId(MESSAGE_UUID);
  }

  @Test
  void shouldUpdateEntityWithoutLastReadMessageId() {
    ChatMember member = createMember(null);

    mapper.updateEntity(member, entity);

    verify(entity).updateLastReadMessageId(null);
  }

  @Test
  void shouldThrowExceptionWhenMemberIsNullDuringUpdate() {
    assertThrows(NullPointerException.class, () -> mapper.updateEntity(null, entity));

    verify(entity, never()).updateLastReadMessageId(org.mockito.ArgumentMatchers.any());
  }

  @Test
  void shouldThrowExceptionWhenEntityIsNullDuringUpdate() {
    ChatMember member = createMember(messageId);

    assertThrows(NullPointerException.class, () -> mapper.updateEntity(member, null));
  }

  private ChatMember createMember(MessageId lastReadMessageId) {
    return ChatMember.reconstitute(
        new ChatMemberId(MEMBER_UUID), user, ChatRole.MEMBER, JOINED_AT, lastReadMessageId);
  }
}
