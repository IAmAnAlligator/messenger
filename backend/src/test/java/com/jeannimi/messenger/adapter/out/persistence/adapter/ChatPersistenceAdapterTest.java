package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.ChatJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.ChatMemberJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.ChatMemberPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.ChatPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.EmailPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.HandlePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UserPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UsernamePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.ChatJpaRepository;
import com.jeannimi.messenger.adapter.out.persistence.repository.UserJpaRepository;
import com.jeannimi.messenger.application.port.out.repository.PrivateChatCreateResult;
import com.jeannimi.messenger.domain.chat.Chat;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatMember;
import com.jeannimi.messenger.domain.chat.ChatMemberId;
import com.jeannimi.messenger.domain.chat.ChatRole;
import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.user.Email;
import com.jeannimi.messenger.domain.user.Handle;
import com.jeannimi.messenger.domain.user.PasswordHash;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.domain.user.Username;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatPersistenceAdapterTest {

  private static final UUID CHAT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final UUID USER_UUID = UUID.fromString("00000000-0000-0000-0000-000000000002");

  private static final UUID SECOND_USER_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000003");

  private static final UUID THIRD_USER_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000004");

  private static final UUID SECOND_CHAT_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000005");

  private static final UUID MEMBER_UUID = UUID.fromString("00000000-0000-0000-0000-000000000006");

  private static final UUID SECOND_MEMBER_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000007");

  private static final UUID THIRD_MEMBER_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000008");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final Instant LAST_MESSAGE_AT = Instant.parse("2026-01-01T11:00:00Z");

  private static final Instant JOINED_AT = Instant.parse("2026-01-01T09:00:00Z");

  private static final String PRIVATE_KEY =
      "00000000-0000-0000-0000-000000000002" + "_" + "00000000-0000-0000-0000-000000000003";

  @Mock private ChatJpaRepository chatJpaRepository;

  @Mock private UserJpaRepository userJpaRepository;

  private ChatPersistenceMapper chatPersistenceMapper;

  private ChatPersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    HandlePersistenceMapper handleMapper = new HandlePersistenceMapper();
    UsernamePersistenceMapper usernameMapper = new UsernamePersistenceMapper();
    EmailPersistenceMapper emailMapper = new EmailPersistenceMapper();

    UserPersistenceMapper userMapper =
        new UserPersistenceMapper(handleMapper, usernameMapper, emailMapper);

    ChatMemberPersistenceMapper chatMemberMapper = new ChatMemberPersistenceMapper(userMapper);

    chatPersistenceMapper = new ChatPersistenceMapper(chatMemberMapper);

    adapter =
        new ChatPersistenceAdapter(chatJpaRepository, userJpaRepository, chatPersistenceMapper);
  }

  // ---------------------------------------------------------------------------
  // getOrCreatePrivateChat
  // ---------------------------------------------------------------------------

  @Test
  void shouldThrowWhenChatIsNullDuringGetOrCreate() {
    assertThatThrownBy(() -> adapter.getOrCreatePrivateChat(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chat");

    verifyNoInteractions(chatJpaRepository, userJpaRepository);
  }

  @Test
  void shouldReturnExistingChatWhenAlreadyExists() {
    Chat chat = createPrivateChat();

    ChatJpaEntity existingEntity = createChatEntity(CHAT_UUID);

    when(chatJpaRepository.insertPrivateChatIfAbsent(
            CHAT_UUID, null, ChatType.PRIVATE.name(), CREATED_AT, LAST_MESSAGE_AT, PRIVATE_KEY))
        .thenReturn(0);

    when(chatJpaRepository.findByPrivateKey(PRIVATE_KEY)).thenReturn(Optional.of(existingEntity));

    PrivateChatCreateResult result = adapter.getOrCreatePrivateChat(chat);

    assertThat(result).isNotNull();
    assertThat(result.created()).isFalse();
    assertThat(result.chat().getId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.chat().getName()).isNull();
    assertThat(result.chat().getType()).isEqualTo(ChatType.PRIVATE);
    assertThat(result.chat().getMembers()).hasSize(2);

    verify(chatJpaRepository)
        .insertPrivateChatIfAbsent(
            CHAT_UUID, null, ChatType.PRIVATE.name(), CREATED_AT, LAST_MESSAGE_AT, PRIVATE_KEY);

    verify(chatJpaRepository).findByPrivateKey(PRIVATE_KEY);
    verify(chatJpaRepository, never()).save(any());

    verifyNoInteractions(userJpaRepository);
  }

  @Test
  void shouldThrowWhenExistingChatCannotBeLoaded() {
    Chat chat = createPrivateChat();

    when(chatJpaRepository.insertPrivateChatIfAbsent(
            CHAT_UUID, null, ChatType.PRIVATE.name(), CREATED_AT, LAST_MESSAGE_AT, PRIVATE_KEY))
        .thenReturn(0);

    when(chatJpaRepository.findByPrivateKey(PRIVATE_KEY)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> adapter.getOrCreatePrivateChat(chat))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Private chat exists but could not be loaded");

    verify(chatJpaRepository).findByPrivateKey(PRIVATE_KEY);
    verify(chatJpaRepository, never()).save(any());

    verifyNoInteractions(userJpaRepository);
  }

  @Test
  void shouldCreatePrivateChatWhenInsertSucceeds() {
    Chat chat = createPrivateChat();

    UserJpaEntity firstUser = createUserEntity(USER_UUID, "usr0001", "user1@example.com");

    UserJpaEntity secondUser = createUserEntity(SECOND_USER_UUID, "usr0002", "user2@example.com");

    ChatJpaEntity entity = createChatEntity(CHAT_UUID);

    when(chatJpaRepository.insertPrivateChatIfAbsent(
            CHAT_UUID, null, ChatType.PRIVATE.name(), CREATED_AT, LAST_MESSAGE_AT, PRIVATE_KEY))
        .thenReturn(1);

    when(userJpaRepository.findAllById(argThat(this::containsBothUsers)))
        .thenReturn(List.of(firstUser, secondUser));

    when(chatJpaRepository.findChatWithMembersById(CHAT_UUID)).thenReturn(Optional.of(entity));

    PrivateChatCreateResult result = adapter.getOrCreatePrivateChat(chat);

    assertThat(result).isNotNull();
    assertThat(result.created()).isTrue();
    assertThat(result.chat().getId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.chat().getName()).isNull();
    assertThat(result.chat().getMembers()).hasSize(2);
    assertThat(entity.getMembers()).hasSize(2);

    verify(chatJpaRepository)
        .insertPrivateChatIfAbsent(
            CHAT_UUID, null, ChatType.PRIVATE.name(), CREATED_AT, LAST_MESSAGE_AT, PRIVATE_KEY);

    verify(userJpaRepository).findAllById(argThat(this::containsBothUsers));

    verify(chatJpaRepository).findChatWithMembersById(CHAT_UUID);
    verify(chatJpaRepository, never()).save(any());
  }

  // ---------------------------------------------------------------------------
  // save
  // ---------------------------------------------------------------------------

  @Test
  void shouldThrowWhenChatIsNullDuringSave() {
    assertThatThrownBy(() -> adapter.save(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chat");

    verifyNoInteractions(chatJpaRepository, userJpaRepository);
  }

  @Test
  void shouldCreateNewEntityWhenChatDoesNotExist() {
    Chat chat = createPrivateChat();

    UserJpaEntity firstUser = createUserEntity(USER_UUID, "usr0001", "user1@example.com");

    UserJpaEntity secondUser = createUserEntity(SECOND_USER_UUID, "usr0002", "user2@example.com");

    when(userJpaRepository.findAllById(argThat(this::containsBothUsers)))
        .thenReturn(List.of(firstUser, secondUser));

    when(chatJpaRepository.findChatWithMembersById(CHAT_UUID)).thenReturn(Optional.empty());

    when(chatJpaRepository.save(any(ChatJpaEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    Chat result = adapter.save(chat);

    assertThat(result).isNotNull();
    assertThat(result.getId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.getName()).isNull();
    assertThat(result.getType()).isEqualTo(ChatType.PRIVATE);
    assertThat(result.getMembers()).hasSize(2);

    verify(userJpaRepository).findAllById(argThat(this::containsBothUsers));

    verify(chatJpaRepository).findChatWithMembersById(CHAT_UUID);
    verify(chatJpaRepository).save(any(ChatJpaEntity.class));
  }

  @Test
  void shouldUpdateExistingEntity() {
    Chat chat = createPrivateChat();

    UserJpaEntity firstUser = createUserEntity(USER_UUID, "usr0001", "user1@example.com");

    UserJpaEntity secondUser = createUserEntity(SECOND_USER_UUID, "usr0002", "user2@example.com");

    ChatJpaEntity existingEntity = createChatEntity(CHAT_UUID);

    when(userJpaRepository.findAllById(argThat(this::containsBothUsers)))
        .thenReturn(List.of(firstUser, secondUser));

    when(chatJpaRepository.findChatWithMembersById(CHAT_UUID))
        .thenReturn(Optional.of(existingEntity));

    Chat result = adapter.save(chat);

    assertThat(result).isNotNull();
    assertThat(result.getId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.getName()).isNull();
    assertThat(result.getMembers()).hasSize(2);
    assertThat(existingEntity.getMembers()).hasSize(2);

    verify(userJpaRepository).findAllById(argThat(this::containsBothUsers));

    verify(chatJpaRepository).findChatWithMembersById(CHAT_UUID);
    verify(chatJpaRepository, never()).save(any());
  }

  @Test
  void shouldSaveGroupChatWithMembers() {
    ChatMember firstMember =
        createChatMember(
            MEMBER_UUID,
            createUser(USER_UUID, "usr0001", "user1@example.com"),
            ChatRole.ADMIN,
            null);

    ChatMember secondMember =
        createChatMember(
            SECOND_MEMBER_UUID,
            createUser(SECOND_USER_UUID, "usr0002", "user2@example.com"),
            ChatRole.MEMBER,
            null);

    ChatMember thirdMember =
        createChatMember(
            THIRD_MEMBER_UUID,
            createUser(THIRD_USER_UUID, "usr0003", "user3@example.com"),
            ChatRole.MEMBER,
            null);

    Chat chat = createGroupChat(Set.of(firstMember, secondMember, thirdMember));

    UserJpaEntity firstUserEntity = createUserEntity(USER_UUID, "usr0001", "user1@example.com");

    UserJpaEntity secondUserEntity =
        createUserEntity(SECOND_USER_UUID, "usr0002", "user2@example.com");

    UserJpaEntity thirdUserEntity =
        createUserEntity(THIRD_USER_UUID, "usr0003", "user3@example.com");

    when(userJpaRepository.findAllById(List.of(USER_UUID, SECOND_USER_UUID, THIRD_USER_UUID)))
        .thenReturn(List.of(firstUserEntity, secondUserEntity, thirdUserEntity));

    when(chatJpaRepository.findChatWithMembersById(CHAT_UUID)).thenReturn(Optional.empty());

    when(chatJpaRepository.save(any(ChatJpaEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    Chat result = adapter.save(chat);

    assertThat(result).isNotNull();
    assertThat(result.getId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.getType()).isEqualTo(ChatType.GROUP);
    assertThat(result.getMembers()).hasSize(3);

    verify(userJpaRepository).findAllById(List.of(USER_UUID, SECOND_USER_UUID, THIRD_USER_UUID));

    verify(chatJpaRepository).findChatWithMembersById(CHAT_UUID);
    verify(chatJpaRepository).save(any(ChatJpaEntity.class));
  }

  @Test
  void shouldThrowWhenSomeUsersAreMissing() {
    Chat chat = createPrivateChat();

    when(userJpaRepository.findAllById(argThat(this::containsBothUsers))).thenReturn(List.of());

    assertThatThrownBy(() -> adapter.save(chat))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Some chat members reference missing users");

    verify(userJpaRepository).findAllById(argThat(this::containsBothUsers));

    verifyNoInteractions(chatJpaRepository);
  }

  // ---------------------------------------------------------------------------
  // findById
  // ---------------------------------------------------------------------------

  @Test
  void shouldThrowWhenChatIdIsNullDuringFindById() {
    assertThatThrownBy(() -> adapter.findById(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chatId");

    verifyNoInteractions(chatJpaRepository, userJpaRepository);
  }

  @Test
  void shouldReturnChatWhenExists() {
    ChatJpaEntity entity = createChatEntity(CHAT_UUID);

    when(chatJpaRepository.findById(CHAT_UUID)).thenReturn(Optional.of(entity));

    Optional<Chat> result = adapter.findById(new ChatId(CHAT_UUID));

    assertThat(result).isPresent();
    assertThat(result.orElseThrow().getId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.orElseThrow().getName()).isNull();
    assertThat(result.orElseThrow().getMembers()).hasSize(2);

    verify(chatJpaRepository).findById(CHAT_UUID);
  }

  @Test
  void shouldReturnEmptyWhenChatDoesNotExist() {
    when(chatJpaRepository.findById(CHAT_UUID)).thenReturn(Optional.empty());

    Optional<Chat> result = adapter.findById(new ChatId(CHAT_UUID));

    assertThat(result).isEmpty();

    verify(chatJpaRepository).findById(CHAT_UUID);
  }

  // ---------------------------------------------------------------------------
  // findByIdWithMembers
  // ---------------------------------------------------------------------------

  @Test
  void shouldThrowWhenChatIdIsNullDuringFindByIdWithMembers() {
    assertThatThrownBy(() -> adapter.findByIdWithMembers(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chatId");

    verifyNoInteractions(chatJpaRepository, userJpaRepository);
  }

  @Test
  void shouldReturnChatWithMembers() {
    ChatJpaEntity entity = createChatEntity(CHAT_UUID);

    when(chatJpaRepository.findChatWithMembersById(CHAT_UUID)).thenReturn(Optional.of(entity));

    Optional<Chat> result = adapter.findByIdWithMembers(new ChatId(CHAT_UUID));

    assertThat(result).isPresent();
    assertThat(result.orElseThrow().getId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.orElseThrow().getMembers()).hasSize(2);

    verify(chatJpaRepository).findChatWithMembersById(CHAT_UUID);
  }

  @Test
  void shouldReturnEmptyWhenChatWithMembersDoesNotExist() {
    when(chatJpaRepository.findChatWithMembersById(CHAT_UUID)).thenReturn(Optional.empty());

    Optional<Chat> result = adapter.findByIdWithMembers(new ChatId(CHAT_UUID));

    assertThat(result).isEmpty();

    verify(chatJpaRepository).findChatWithMembersById(CHAT_UUID);
  }

  // ---------------------------------------------------------------------------
  // delete
  // ---------------------------------------------------------------------------

  @Test
  void shouldThrowWhenChatIsNullDuringDelete() {
    assertThatThrownBy(() -> adapter.delete(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("chat");

    verifyNoInteractions(chatJpaRepository, userJpaRepository);
  }

  @Test
  void shouldDeleteChatById() {
    Chat chat = createPrivateChat();

    adapter.delete(chat);

    verify(chatJpaRepository).deleteById(CHAT_UUID);
    verifyNoInteractions(userJpaRepository);
  }

  // ---------------------------------------------------------------------------
  // findByPrivateKey
  // ---------------------------------------------------------------------------

  @Test
  void shouldReturnChatWhenPrivateKeyExists() {
    ChatJpaEntity entity = createChatEntity(CHAT_UUID);

    when(chatJpaRepository.findByPrivateKey(PRIVATE_KEY)).thenReturn(Optional.of(entity));

    Optional<Chat> result = adapter.findByPrivateKey(PRIVATE_KEY);

    assertThat(result).isPresent();
    assertThat(result.orElseThrow().getId()).isEqualTo(new ChatId(CHAT_UUID));
    assertThat(result.orElseThrow().getName()).isNull();
    assertThat(result.orElseThrow().getMembers()).hasSize(2);

    verify(chatJpaRepository).findByPrivateKey(PRIVATE_KEY);
  }

  @Test
  void shouldReturnEmptyWhenPrivateKeyDoesNotExist() {
    when(chatJpaRepository.findByPrivateKey(PRIVATE_KEY)).thenReturn(Optional.empty());

    Optional<Chat> result = adapter.findByPrivateKey(PRIVATE_KEY);

    assertThat(result).isEmpty();

    verify(chatJpaRepository).findByPrivateKey(PRIVATE_KEY);
  }

  // ---------------------------------------------------------------------------
  // findByIdsWithMembers
  // ---------------------------------------------------------------------------

  @Test
  void shouldReturnEmptyWhenIdsAreNull() {
    List<Chat> result = adapter.findByIdsWithMembers(null);

    assertThat(result).isEmpty();

    verifyNoInteractions(chatJpaRepository, userJpaRepository);
  }

  @Test
  void shouldReturnEmptyWhenIdsAreEmpty() {
    List<Chat> result = adapter.findByIdsWithMembers(List.of());

    assertThat(result).isEmpty();

    verifyNoInteractions(chatJpaRepository, userJpaRepository);
  }

  @Test
  void shouldReturnChatsByIds() {
    ChatJpaEntity firstEntity = createChatEntity(CHAT_UUID);
    ChatJpaEntity secondEntity = createChatEntity(SECOND_CHAT_UUID);

    when(chatJpaRepository.findAllByIdIn(List.of(CHAT_UUID, SECOND_CHAT_UUID)))
        .thenReturn(List.of(firstEntity, secondEntity));

    List<Chat> result =
        adapter.findByIdsWithMembers(List.of(new ChatId(CHAT_UUID), new ChatId(SECOND_CHAT_UUID)));

    assertThat(result).hasSize(2);
    assertThat(result)
        .extracting(Chat::getId)
        .containsExactly(new ChatId(CHAT_UUID), new ChatId(SECOND_CHAT_UUID));

    assertThat(result)
        .allSatisfy(
            chat -> {
              assertThat(chat.getName()).isNull();
              assertThat(chat.getMembers()).hasSize(2);
            });

    verify(chatJpaRepository).findAllByIdIn(List.of(CHAT_UUID, SECOND_CHAT_UUID));
  }

  @Test
  void shouldReturnEmptyWhenNoChatsAreFound() {
    when(chatJpaRepository.findAllByIdIn(List.of(CHAT_UUID))).thenReturn(List.of());

    List<Chat> result = adapter.findByIdsWithMembers(List.of(new ChatId(CHAT_UUID)));

    assertThat(result).isEmpty();

    verify(chatJpaRepository).findAllByIdIn(List.of(CHAT_UUID));
  }

  // ---------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------

  private Chat createPrivateChat() {
    ChatMember firstMember =
        createChatMember(
            MEMBER_UUID,
            createUser(USER_UUID, "usr0001", "user1@example.com"),
            ChatRole.ADMIN,
            null);

    ChatMember secondMember =
        createChatMember(
            SECOND_MEMBER_UUID,
            createUser(SECOND_USER_UUID, "usr0002", "user2@example.com"),
            ChatRole.MEMBER,
            null);

    return Chat.reconstitute(
        new ChatId(CHAT_UUID),
        null,
        ChatType.PRIVATE,
        Set.of(firstMember, secondMember),
        CREATED_AT,
        LAST_MESSAGE_AT,
        PRIVATE_KEY);
  }

  private Chat createGroupChat(Set<ChatMember> members) {
    return Chat.reconstitute(
        new ChatId(CHAT_UUID),
        "Test group",
        ChatType.GROUP,
        members,
        CREATED_AT,
        LAST_MESSAGE_AT,
        null);
  }

  private ChatMember createChatMember(
      UUID memberId, User user, ChatRole role, UUID lastReadMessageId) {

    return ChatMember.reconstitute(
        new ChatMemberId(memberId),
        user,
        role,
        JOINED_AT,
        lastReadMessageId != null
            ? new com.jeannimi.messenger.domain.message.MessageId(lastReadMessageId)
            : null);
  }

  private User createUser(UUID id, String handle, String email) {
    return User.reconstitute(
        new UserId(id),
        new Handle(handle),
        new Username("Test User"),
        new Email(email),
        new PasswordHash("hashed-password"),
        Role.USER,
        CREATED_AT);
  }

  private ChatJpaEntity createChatEntity(UUID id) {
    ChatJpaEntity entity =
        new ChatJpaEntity(id, null, ChatType.PRIVATE, CREATED_AT, LAST_MESSAGE_AT, PRIVATE_KEY);

    UserJpaEntity firstUser = createUserEntity(USER_UUID, "usr0001", "user1@example.com");

    UserJpaEntity secondUser = createUserEntity(SECOND_USER_UUID, "usr0002", "user2@example.com");

    entity.addMember(
        new ChatMemberJpaEntity(MEMBER_UUID, firstUser, ChatRole.ADMIN, JOINED_AT, null));

    entity.addMember(
        new ChatMemberJpaEntity(SECOND_MEMBER_UUID, secondUser, ChatRole.MEMBER, JOINED_AT, null));

    return entity;
  }

  private UserJpaEntity createUserEntity(UUID id, String handle, String email) {

    return new UserJpaEntity(
        id,
        new HandleJpaEntity(handle),
        new UsernameJpaEntity("Test User"),
        new EmailJpaEntity(email),
        new PasswordJpaEntity("hashed-password"),
        Role.USER,
        CREATED_AT);
  }

  private boolean containsBothUsers(Iterable<UUID> ids) {
    if (ids == null) {
      return false;
    }

    Set<UUID> actualIds =
        StreamSupport.stream(ids.spliterator(), false).collect(Collectors.toSet());

    return actualIds.equals(Set.of(USER_UUID, SECOND_USER_UUID));
  }
}
