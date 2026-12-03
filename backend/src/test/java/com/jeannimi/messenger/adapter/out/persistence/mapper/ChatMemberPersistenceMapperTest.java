package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.jeannimi.messenger.adapter.out.persistence.entity.ChatMemberJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
import com.jeannimi.messenger.domain.chat.ChatMember;
import com.jeannimi.messenger.domain.chat.ChatMemberId;
import com.jeannimi.messenger.domain.chat.ChatRole;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.Email;
import com.jeannimi.messenger.domain.user.Handle;
import com.jeannimi.messenger.domain.user.PasswordHash;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.domain.user.Username;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatMemberPersistenceMapperTest {

  private static final UUID MEMBER_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID USER_UUID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final UUID MESSAGE_UUID = UUID.fromString("30000000-0000-0000-0000-000000000001");

  private static final Instant JOINED_AT = Instant.parse("2026-01-01T12:00:00Z");

  private static final Instant USER_CREATED_AT = Instant.parse("2025-12-01T12:00:00Z");

  private ChatMemberPersistenceMapper mapper;

  private UserJpaEntity userEntity;
  private User user;
  private ChatMemberJpaEntity entity;

  @BeforeEach
  void setUp() {
    UserPersistenceMapper userMapper =
        new UserPersistenceMapper(
            new HandlePersistenceMapper(),
            new UsernamePersistenceMapper(),
            new EmailPersistenceMapper());

    mapper = new ChatMemberPersistenceMapper(userMapper);

    userEntity = createUserEntity();
    user = createUser();

    entity = createEntity(MESSAGE_UUID);
  }

  @Test
  void shouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void shouldMapEntityToDomainWithLastReadMessageId() {
    ChatMember result = mapper.toDomain(entity);

    assertEquals(new ChatMemberId(MEMBER_UUID), result.getId());
    assertEquals(user, result.getUser());
    assertEquals(ChatRole.MEMBER, result.getRole());
    assertEquals(JOINED_AT, result.getJoinedAt());
    assertEquals(new MessageId(MESSAGE_UUID), result.getLastReadMessageId());
  }

  @Test
  void shouldMapEntityToDomainWithoutLastReadMessageId() {
    ChatMemberJpaEntity entityWithoutLastReadMessage = createEntity(null);

    ChatMember result = mapper.toDomain(entityWithoutLastReadMessage);

    assertEquals(new ChatMemberId(MEMBER_UUID), result.getId());
    assertEquals(user, result.getUser());
    assertEquals(ChatRole.MEMBER, result.getRole());
    assertEquals(JOINED_AT, result.getJoinedAt());
    assertNull(result.getLastReadMessageId());
  }

  @Test
  void shouldReturnNullWhenMemberIsNull() {
    assertNull(mapper.toEntity(null, userEntity));
  }

  @Test
  void shouldThrowExceptionWhenUserIsNull() {
    ChatMember member = createMember(new MessageId(MESSAGE_UUID));

    assertThrows(NullPointerException.class, () -> mapper.toEntity(member, null));
  }

  @Test
  void shouldMapMemberToEntityWithLastReadMessageId() {
    ChatMember member = createMember(new MessageId(MESSAGE_UUID));

    ChatMemberJpaEntity result = mapper.toEntity(member, userEntity);

    assertEquals(MEMBER_UUID, result.getId());
    assertEquals(userEntity, result.getUser());
    assertEquals(ChatRole.MEMBER, result.getRole());
    assertEquals(JOINED_AT, result.getJoinedAt());
    assertEquals(MESSAGE_UUID, result.getLastReadMessageId());
  }

  @Test
  void shouldMapMemberToEntityWithoutLastReadMessageId() {
    ChatMember member = createMember(null);

    ChatMemberJpaEntity result = mapper.toEntity(member, userEntity);

    assertEquals(MEMBER_UUID, result.getId());
    assertEquals(userEntity, result.getUser());
    assertEquals(ChatRole.MEMBER, result.getRole());
    assertEquals(JOINED_AT, result.getJoinedAt());
    assertNull(result.getLastReadMessageId());
  }

  @Test
  void shouldUpdateEntityWithLastReadMessageId() {
    ChatMember member = createMember(new MessageId(MESSAGE_UUID));

    mapper.updateEntity(member, entity);

    assertEquals(MESSAGE_UUID, entity.getLastReadMessageId());
  }

  @Test
  void shouldUpdateEntityWithoutLastReadMessageId() {
    ChatMember member = createMember(null);

    mapper.updateEntity(member, entity);

    assertNull(entity.getLastReadMessageId());
  }

  @Test
  void shouldThrowExceptionWhenMemberIsNullDuringUpdate() {
    assertThrows(NullPointerException.class, () -> mapper.updateEntity(null, entity));
  }

  @Test
  void shouldThrowExceptionWhenEntityIsNullDuringUpdate() {
    ChatMember member = createMember(new MessageId(MESSAGE_UUID));

    assertThrows(NullPointerException.class, () -> mapper.updateEntity(member, null));
  }

  private ChatMemberJpaEntity createEntity(UUID lastReadMessageId) {
    return new ChatMemberJpaEntity(
        MEMBER_UUID, userEntity, ChatRole.MEMBER, JOINED_AT, lastReadMessageId);
  }

  private ChatMember createMember(MessageId lastReadMessageId) {
    return ChatMember.reconstitute(
        new ChatMemberId(MEMBER_UUID), user, ChatRole.MEMBER, JOINED_AT, lastReadMessageId);
  }

  private User createUser() {
    return User.reconstitute(
        new UserId(USER_UUID),
        new Handle("abc1234"),
        new Username("Alex"),
        new Email("alex@example.com"),
        new PasswordHash("encoded-password-hash"),
        Role.USER,
        USER_CREATED_AT);
  }

  private UserJpaEntity createUserEntity() {
    return new UserJpaEntity(
        USER_UUID,
        new HandleJpaEntity("abc1234"),
        new UsernameJpaEntity("Alex"),
        new EmailJpaEntity("alex@example.com"),
        new PasswordJpaEntity("encoded-password-hash"),
        Role.USER,
        USER_CREATED_AT);
  }
}
