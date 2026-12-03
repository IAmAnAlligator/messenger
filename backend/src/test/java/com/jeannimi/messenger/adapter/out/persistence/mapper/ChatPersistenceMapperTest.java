package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jeannimi.messenger.adapter.out.persistence.entity.ChatJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.ChatMemberJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
import com.jeannimi.messenger.domain.chat.Chat;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatMember;
import com.jeannimi.messenger.domain.chat.ChatMemberId;
import com.jeannimi.messenger.domain.chat.ChatRole;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.message.MessageId;
import com.jeannimi.messenger.domain.user.Email;
import com.jeannimi.messenger.domain.user.Handle;
import com.jeannimi.messenger.domain.user.PasswordHash;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.domain.user.Username;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatPersistenceMapperTest {

  private static final UUID CHAT_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID USER_1_UUID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final UUID USER_2_UUID = UUID.fromString("20000000-0000-0000-0000-000000000002");

  private static final UUID USER_3_UUID = UUID.fromString("20000000-0000-0000-0000-000000000003");

  private static final UUID MEMBER_1_UUID = UUID.fromString("30000000-0000-0000-0000-000000000001");

  private static final UUID MEMBER_2_UUID = UUID.fromString("30000000-0000-0000-0000-000000000002");

  private static final UUID MEMBER_3_UUID = UUID.fromString("30000000-0000-0000-0000-000000000003");

  private static final UUID MESSAGE_1_UUID =
      UUID.fromString("40000000-0000-0000-0000-000000000001");

  private static final UUID MESSAGE_2_UUID =
      UUID.fromString("40000000-0000-0000-0000-000000000002");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final Instant JOINED_AT = Instant.parse("2026-01-01T11:00:00Z");

  private static final Instant LAST_MESSAGE_AT = Instant.parse("2026-01-02T10:00:00Z");

  private ChatPersistenceMapper mapper;

  private User user1;
  private User user2;
  private User user3;

  private UserJpaEntity userEntity1;
  private UserJpaEntity userEntity2;
  private UserJpaEntity userEntity3;

  @BeforeEach
  void setUp() {
    UserPersistenceMapper userMapper =
        new UserPersistenceMapper(
            new HandlePersistenceMapper(),
            new UsernamePersistenceMapper(),
            new EmailPersistenceMapper());

    ChatMemberPersistenceMapper memberMapper = new ChatMemberPersistenceMapper(userMapper);

    mapper = new ChatPersistenceMapper(memberMapper);

    user1 = createUser(USER_1_UUID, "user001", "Alex");
    user2 = createUser(USER_2_UUID, "user002", "Bob");
    user3 = createUser(USER_3_UUID, "user003", "Charlie");

    userEntity1 = createUserEntity(USER_1_UUID, "user001", "Alex");
    userEntity2 = createUserEntity(USER_2_UUID, "user002", "Bob");
    userEntity3 = createUserEntity(USER_3_UUID, "user003", "Charlie");
  }

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapChatWithMembers() {
    ChatJpaEntity entity = createChatEntity();

    entity.addMember(
        createMemberEntity(MEMBER_1_UUID, userEntity1, ChatRole.ADMIN, MESSAGE_1_UUID));

    entity.addMember(createMemberEntity(MEMBER_2_UUID, userEntity2, ChatRole.MEMBER, null));

    Chat result = mapper.toDomain(entity);

    assertEquals(new ChatId(CHAT_UUID), result.getId());
    assertEquals("Test chat", result.getName());
    assertEquals(ChatType.GROUP, result.getType());
    assertEquals(CREATED_AT, result.getCreatedAt());
    assertEquals(LAST_MESSAGE_AT, result.getLastMessageAt());
    assertNull(result.getPrivateKey());

    assertEquals(2, result.getMembers().size());

    ChatMember member1 = findMember(result, USER_1_UUID);
    ChatMember member2 = findMember(result, USER_2_UUID);

    assertEquals(new ChatMemberId(MEMBER_1_UUID), member1.getId());
    assertEquals(user1, member1.getUser());
    assertEquals(ChatRole.ADMIN, member1.getRole());
    assertEquals(JOINED_AT, member1.getJoinedAt());
    assertEquals(new MessageId(MESSAGE_1_UUID), member1.getLastReadMessageId());

    assertEquals(new ChatMemberId(MEMBER_2_UUID), member2.getId());
    assertEquals(user2, member2.getUser());
    assertEquals(ChatRole.MEMBER, member2.getRole());
    assertEquals(JOINED_AT, member2.getJoinedAt());
    assertNull(member2.getLastReadMessageId());
  }

  @Test
  void toDomainShouldMapChatWithoutLastMessageAt() {
    ChatJpaEntity entity =
        new ChatJpaEntity(CHAT_UUID, "Test chat", ChatType.GROUP, CREATED_AT, null, null);

    entity.addMember(createMemberEntity(MEMBER_1_UUID, userEntity1, ChatRole.ADMIN, null));

    Chat result = mapper.toDomain(entity);

    assertEquals(new ChatId(CHAT_UUID), result.getId());
    assertNull(result.getLastMessageAt());
    assertEquals(1, result.getMembers().size());
  }

  @Test
  void toEntityShouldReturnNullWhenChatIsNull() {
    assertNull(mapper.toEntity(null, null));
  }

  @Test
  void toEntityShouldThrowWhenUsersMapIsNull() {
    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, null),
            createMember(MEMBER_2_UUID, user2, ChatRole.MEMBER, null));

    assertThrows(NullPointerException.class, () -> mapper.toEntity(chat, null));
  }

  @Test
  void toEntityShouldMapChatWithMembers() {
    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, new MessageId(MESSAGE_1_UUID)),
            createMember(MEMBER_2_UUID, user2, ChatRole.MEMBER, null));

    ChatJpaEntity result = mapper.toEntity(chat, usersMap());

    assertEquals(CHAT_UUID, result.getId());
    assertEquals("Test chat", result.getName());
    assertEquals(ChatType.GROUP, result.getType());
    assertEquals(CREATED_AT, result.getCreatedAt());
    assertEquals(LAST_MESSAGE_AT, result.getLastMessageAt());
    assertNull(result.getPrivateKey());

    assertEquals(2, result.getMembers().size());

    Map<UUID, ChatMemberJpaEntity> members =
        result.getMembers().stream()
            .collect(Collectors.toMap(member -> member.getUser().getId(), Function.identity()));

    ChatMemberJpaEntity member1 = members.get(USER_1_UUID);
    ChatMemberJpaEntity member2 = members.get(USER_2_UUID);

    assertEquals(MEMBER_1_UUID, member1.getId());
    assertEquals(ChatRole.ADMIN, member1.getRole());
    assertEquals(JOINED_AT, member1.getJoinedAt());
    assertEquals(MESSAGE_1_UUID, member1.getLastReadMessageId());

    assertEquals(MEMBER_2_UUID, member2.getId());
    assertEquals(ChatRole.MEMBER, member2.getRole());
    assertEquals(JOINED_AT, member2.getJoinedAt());
    assertNull(member2.getLastReadMessageId());
  }

  @Test
  void toEntityShouldThrowWhenUserIsMissing() {
    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, null),
            createMember(MEMBER_2_UUID, user2, ChatRole.MEMBER, null));

    Map<UUID, UserJpaEntity> users = Map.of(USER_1_UUID, userEntity1);

    IllegalStateException exception =
        assertThrows(IllegalStateException.class, () -> mapper.toEntity(chat, users));

    assertEquals("User not found for chat member: " + USER_2_UUID, exception.getMessage());
  }

  @Test
  void updateEntityShouldUpdateChatFields() {
    ChatJpaEntity entity = createChatEntity();

    entity.addMember(createMemberEntity(MEMBER_1_UUID, userEntity1, ChatRole.ADMIN, null));

    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, null),
            createMember(MEMBER_2_UUID, user2, ChatRole.MEMBER, null));

    mapper.updateEntity(chat, entity, usersMap());

    assertEquals("Test chat", entity.getName());
    assertEquals(LAST_MESSAGE_AT, entity.getLastMessageAt());
  }

  @Test
  void updateEntityShouldAddAndRemoveMembersAndUpdateExistingMembers() {
    ChatJpaEntity entity = createChatEntity();

    ChatMemberJpaEntity existingMember1 =
        createMemberEntity(MEMBER_1_UUID, userEntity1, ChatRole.ADMIN, MESSAGE_1_UUID);

    ChatMemberJpaEntity existingMember2 =
        createMemberEntity(MEMBER_2_UUID, userEntity2, ChatRole.MEMBER, null);

    entity.addMember(existingMember1);
    entity.addMember(existingMember2);

    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, null),
            createMember(MEMBER_3_UUID, user3, ChatRole.MEMBER, new MessageId(MESSAGE_2_UUID)));

    mapper.updateEntity(chat, entity, usersMap());

    assertEquals("Test chat", entity.getName());
    assertEquals(LAST_MESSAGE_AT, entity.getLastMessageAt());

    assertEquals(2, entity.getMembers().size());

    Map<UUID, ChatMemberJpaEntity> members =
        entity.getMembers().stream()
            .collect(Collectors.toMap(member -> member.getUser().getId(), Function.identity()));

    assertTrue(members.containsKey(USER_1_UUID));
    assertTrue(members.containsKey(USER_3_UUID));
    assertTrue(!members.containsKey(USER_2_UUID));

    ChatMemberJpaEntity updatedMember1 = members.get(USER_1_UUID);

    assertEquals(MEMBER_1_UUID, updatedMember1.getId());
    assertNull(updatedMember1.getLastReadMessageId());

    ChatMemberJpaEntity addedMember3 = members.get(USER_3_UUID);

    assertEquals(MEMBER_3_UUID, addedMember3.getId());
    assertEquals(ChatRole.MEMBER, addedMember3.getRole());
    assertEquals(MESSAGE_2_UUID, addedMember3.getLastReadMessageId());
  }

  @Test
  void updateEntityShouldKeepExistingMembersWhenDomainMembersAreUnchanged() {
    ChatJpaEntity entity = createChatEntity();

    ChatMemberJpaEntity existingMember1 =
        createMemberEntity(MEMBER_1_UUID, userEntity1, ChatRole.ADMIN, MESSAGE_1_UUID);

    ChatMemberJpaEntity existingMember2 =
        createMemberEntity(MEMBER_2_UUID, userEntity2, ChatRole.MEMBER, null);

    entity.addMember(existingMember1);
    entity.addMember(existingMember2);

    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, new MessageId(MESSAGE_2_UUID)),
            createMember(MEMBER_2_UUID, user2, ChatRole.MEMBER, null));

    mapper.updateEntity(chat, entity, usersMap());

    assertEquals(2, entity.getMembers().size());

    Map<UUID, ChatMemberJpaEntity> members =
        entity.getMembers().stream()
            .collect(Collectors.toMap(member -> member.getUser().getId(), Function.identity()));

    assertEquals(MESSAGE_2_UUID, members.get(USER_1_UUID).getLastReadMessageId());
    assertNull(members.get(USER_2_UUID).getLastReadMessageId());

    assertEquals(MEMBER_1_UUID, members.get(USER_1_UUID).getId());
    assertEquals(MEMBER_2_UUID, members.get(USER_2_UUID).getId());
  }

  @Test
  void updateEntityShouldThrowWhenChatIsNull() {
    ChatJpaEntity entity = createChatEntity();

    assertThrows(NullPointerException.class, () -> mapper.updateEntity(null, entity, usersMap()));
  }

  @Test
  void updateEntityShouldThrowWhenEntityIsNull() {
    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, null),
            createMember(MEMBER_2_UUID, user2, ChatRole.MEMBER, null));

    assertThrows(NullPointerException.class, () -> mapper.updateEntity(chat, null, usersMap()));
  }

  @Test
  void updateEntityShouldThrowWhenUsersMapIsNull() {
    ChatJpaEntity entity = createChatEntity();

    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, null),
            createMember(MEMBER_2_UUID, user2, ChatRole.MEMBER, null));

    assertThrows(NullPointerException.class, () -> mapper.updateEntity(chat, entity, null));
  }

  @Test
  void updateEntityShouldThrowWhenNewMemberUserIsMissing() {
    ChatJpaEntity entity = createChatEntity();

    entity.addMember(createMemberEntity(MEMBER_1_UUID, userEntity1, ChatRole.ADMIN, null));

    Chat chat =
        createChat(
            createMember(MEMBER_1_UUID, user1, ChatRole.ADMIN, null),
            createMember(MEMBER_3_UUID, user3, ChatRole.MEMBER, null));

    Map<UUID, UserJpaEntity> users = Map.of(USER_1_UUID, userEntity1);

    IllegalStateException exception =
        assertThrows(IllegalStateException.class, () -> mapper.updateEntity(chat, entity, users));

    assertEquals("User not found for chat member: " + USER_3_UUID, exception.getMessage());
  }

  private Chat createChat(ChatMember... members) {
    return Chat.reconstitute(
        new ChatId(CHAT_UUID),
        "Test chat",
        ChatType.GROUP,
        Set.of(members),
        CREATED_AT,
        LAST_MESSAGE_AT,
        null);
  }

  private ChatMember createMember(
      UUID memberId, User user, ChatRole role, MessageId lastReadMessageId) {

    return ChatMember.reconstitute(
        new ChatMemberId(memberId), user, role, JOINED_AT, lastReadMessageId);
  }

  private ChatJpaEntity createChatEntity() {
    return new ChatJpaEntity(
        CHAT_UUID, "Test chat", ChatType.GROUP, CREATED_AT, LAST_MESSAGE_AT, null);
  }

  private ChatMemberJpaEntity createMemberEntity(
      UUID memberId, UserJpaEntity user, ChatRole role, UUID lastReadMessageId) {

    return new ChatMemberJpaEntity(memberId, user, role, JOINED_AT, lastReadMessageId);
  }

  private User createUser(UUID id, String handle, String username) {
    return User.reconstitute(
        new UserId(id),
        new Handle(handle),
        new Username(username),
        new Email(username.toLowerCase() + "@example.com"),
        new PasswordHash("encoded-password-hash"),
        Role.USER,
        CREATED_AT);
  }

  private UserJpaEntity createUserEntity(UUID id, String handle, String username) {

    return new UserJpaEntity(
        id,
        new HandleJpaEntity(handle),
        new UsernameJpaEntity(username),
        new EmailJpaEntity(username.toLowerCase() + "@example.com"),
        new PasswordJpaEntity("encoded-password-hash"),
        Role.USER,
        CREATED_AT);
  }

  private Map<UUID, UserJpaEntity> usersMap() {
    return Map.of(
        USER_1_UUID, userEntity1,
        USER_2_UUID, userEntity2,
        USER_3_UUID, userEntity3);
  }

  private ChatMember findMember(Chat chat, UUID userId) {
    return chat.getMembers().stream()
        .filter(member -> member.getUserId().value().equals(userId))
        .findFirst()
        .orElseThrow();
  }
}
