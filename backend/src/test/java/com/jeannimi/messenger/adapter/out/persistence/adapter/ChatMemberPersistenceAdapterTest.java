package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.ChatMemberJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.ChatMemberPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.EmailPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.HandlePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UserPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UsernamePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.ChatMemberJpaRepository;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.chat.ChatMember;
import com.jeannimi.messenger.domain.chat.ChatMemberId;
import com.jeannimi.messenger.domain.chat.ChatRole;
import com.jeannimi.messenger.domain.message.MessageId;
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
class ChatMemberPersistenceAdapterTest {

  private static final UUID CHAT_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID USER_UUID = UUID.fromString("20000000-0000-0000-0000-000000000002");

  private static final UUID MESSAGE_UUID = UUID.fromString("30000000-0000-0000-0000-000000000003");

  private static final UUID NEXT_MESSAGE_UUID =
      UUID.fromString("40000000-0000-0000-0000-000000000004");

  private static final UUID SECOND_CHAT_UUID =
      UUID.fromString("50000000-0000-0000-0000-000000000005");

  private static final UUID CHAT_MEMBER_UUID =
      UUID.fromString("60000000-0000-0000-0000-000000000006");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final Instant JOINED_AT = Instant.parse("2026-01-01T11:00:00Z");

  private static final Instant CURSOR_TIME = Instant.parse("2026-01-01T12:00:00Z");

  @Mock private ChatMemberJpaRepository chatMemberJpaRepository;

  private ChatMemberPersistenceMapper chatMemberPersistenceMapper;

  private ChatMemberPersistenceAdapter adapter;

  private ChatId chatId;
  private UserId userId;
  private MessageId messageId;
  private MessageId nextMessageId;

  @BeforeEach
  void setUp() {
    chatId = new ChatId(CHAT_UUID);
    userId = new UserId(USER_UUID);
    messageId = new MessageId(MESSAGE_UUID);
    nextMessageId = new MessageId(NEXT_MESSAGE_UUID);

    UserPersistenceMapper userPersistenceMapper =
        new UserPersistenceMapper(
            new HandlePersistenceMapper(),
            new UsernamePersistenceMapper(),
            new EmailPersistenceMapper());

    chatMemberPersistenceMapper = new ChatMemberPersistenceMapper(userPersistenceMapper);

    adapter =
        new ChatMemberPersistenceAdapter(chatMemberJpaRepository, chatMemberPersistenceMapper);
  }

  @Test
  void shouldFindAllByChatId() {
    ChatMemberJpaEntity firstEntity =
        createChatMemberEntity(CHAT_MEMBER_UUID, createUserEntity(), ChatRole.ADMIN, null);

    UUID secondMemberUuid = UUID.fromString("70000000-0000-0000-0000-000000000007");

    ChatMemberJpaEntity secondEntity =
        createChatMemberEntity(secondMemberUuid, createUserEntity(), ChatRole.MEMBER, MESSAGE_UUID);

    when(chatMemberJpaRepository.findAllByChat_Id(CHAT_UUID))
        .thenReturn(List.of(firstEntity, secondEntity));

    List<ChatMember> result = adapter.findAllByChatId(chatId);

    assertEquals(2, result.size());

    assertEquals(new ChatMemberId(CHAT_MEMBER_UUID), result.get(0).getId());
    assertEquals(userId, result.get(0).getUserId());
    assertEquals(ChatRole.ADMIN, result.get(0).getRole());
    assertEquals(JOINED_AT, result.get(0).getJoinedAt());
    assertEquals(null, result.get(0).getLastReadMessageId());

    assertEquals(new ChatMemberId(secondMemberUuid), result.get(1).getId());
    assertEquals(userId, result.get(1).getUserId());
    assertEquals(ChatRole.MEMBER, result.get(1).getRole());
    assertEquals(new MessageId(MESSAGE_UUID), result.get(1).getLastReadMessageId());

    verify(chatMemberJpaRepository).findAllByChat_Id(CHAT_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReturnEmptyListWhenNoMembersFound() {
    when(chatMemberJpaRepository.findAllByChat_Id(CHAT_UUID)).thenReturn(List.of());

    List<ChatMember> result = adapter.findAllByChatId(chatId);

    assertNotNull(result);
    assertTrue(result.isEmpty());

    verify(chatMemberJpaRepository).findAllByChat_Id(CHAT_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldUpdateLastReadMessageId() {
    when(chatMemberJpaRepository.updateLastReadMessageId(CHAT_UUID, USER_UUID, MESSAGE_UUID))
        .thenReturn(1);

    int result = adapter.updateLastReadMessageId(chatId, userId, messageId);

    assertEquals(1, result);

    verify(chatMemberJpaRepository).updateLastReadMessageId(CHAT_UUID, USER_UUID, MESSAGE_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReturnZeroWhenLastReadMessageWasNotUpdated() {
    when(chatMemberJpaRepository.updateLastReadMessageId(CHAT_UUID, USER_UUID, MESSAGE_UUID))
        .thenReturn(0);

    int result = adapter.updateLastReadMessageId(chatId, userId, messageId);

    assertEquals(0, result);

    verify(chatMemberJpaRepository).updateLastReadMessageId(CHAT_UUID, USER_UUID, MESSAGE_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldFindByChatIdAndUserId() {
    ChatMemberJpaEntity entity =
        createChatMemberEntity(CHAT_MEMBER_UUID, createUserEntity(), ChatRole.ADMIN, MESSAGE_UUID);

    when(chatMemberJpaRepository.findByChat_IdAndUser_Id(CHAT_UUID, USER_UUID))
        .thenReturn(Optional.of(entity));

    Optional<ChatMember> result = adapter.findByChatIdAndUserId(chatId, userId);

    assertTrue(result.isPresent());

    ChatMember member = result.orElseThrow();

    assertEquals(new ChatMemberId(CHAT_MEMBER_UUID), member.getId());
    assertEquals(userId, member.getUserId());
    assertEquals(ChatRole.ADMIN, member.getRole());
    assertEquals(JOINED_AT, member.getJoinedAt());
    assertEquals(messageId, member.getLastReadMessageId());

    verify(chatMemberJpaRepository).findByChat_IdAndUser_Id(CHAT_UUID, USER_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReturnEmptyWhenMemberDoesNotExist() {
    when(chatMemberJpaRepository.findByChat_IdAndUser_Id(CHAT_UUID, USER_UUID))
        .thenReturn(Optional.empty());

    Optional<ChatMember> result = adapter.findByChatIdAndUserId(chatId, userId);

    assertTrue(result.isEmpty());

    verify(chatMemberJpaRepository).findByChat_IdAndUser_Id(CHAT_UUID, USER_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReturnTrueWhenMemberExists() {
    when(chatMemberJpaRepository.existsByChat_IdAndUser_Id(CHAT_UUID, USER_UUID)).thenReturn(true);

    boolean result = adapter.existsByChatIdAndUserId(chatId, userId);

    assertTrue(result);

    verify(chatMemberJpaRepository).existsByChat_IdAndUser_Id(CHAT_UUID, USER_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReturnFalseWhenMemberDoesNotExist() {
    when(chatMemberJpaRepository.existsByChat_IdAndUser_Id(CHAT_UUID, USER_UUID)).thenReturn(false);

    boolean result = adapter.existsByChatIdAndUserId(chatId, userId);

    assertFalse(result);

    verify(chatMemberJpaRepository).existsByChat_IdAndUser_Id(CHAT_UUID, USER_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldFindFirstPageIds() {
    int limit = 20;

    when(chatMemberJpaRepository.findFirstPageIds(USER_UUID, PageRequest.of(0, limit)))
        .thenReturn(List.of(CHAT_UUID, SECOND_CHAT_UUID));

    List<ChatId> result = adapter.findFirstPageIds(userId, limit);

    assertEquals(List.of(new ChatId(CHAT_UUID), new ChatId(SECOND_CHAT_UUID)), result);

    verify(chatMemberJpaRepository).findFirstPageIds(USER_UUID, PageRequest.of(0, limit));
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReturnEmptyFirstPageWhenNoChatIdsFound() {
    int limit = 20;

    when(chatMemberJpaRepository.findFirstPageIds(USER_UUID, PageRequest.of(0, limit)))
        .thenReturn(List.of());

    List<ChatId> result = adapter.findFirstPageIds(userId, limit);

    assertNotNull(result);
    assertTrue(result.isEmpty());

    verify(chatMemberJpaRepository).findFirstPageIds(USER_UUID, PageRequest.of(0, limit));
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldFindNextPageIds() {
    int limit = 10;

    when(chatMemberJpaRepository.findNextPageIds(
            USER_UUID, CURSOR_TIME, CHAT_UUID, PageRequest.of(0, limit)))
        .thenReturn(List.of(SECOND_CHAT_UUID));

    List<ChatId> result = adapter.findNextPageIds(userId, CURSOR_TIME, chatId, limit);

    assertEquals(List.of(new ChatId(SECOND_CHAT_UUID)), result);

    verify(chatMemberJpaRepository)
        .findNextPageIds(USER_UUID, CURSOR_TIME, CHAT_UUID, PageRequest.of(0, limit));
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReturnEmptyNextPageWhenNoChatIdsFound() {
    int limit = 10;

    when(chatMemberJpaRepository.findNextPageIds(
            USER_UUID, CURSOR_TIME, CHAT_UUID, PageRequest.of(0, limit)))
        .thenReturn(List.of());

    List<ChatId> result = adapter.findNextPageIds(userId, CURSOR_TIME, chatId, limit);

    assertNotNull(result);
    assertTrue(result.isEmpty());

    verify(chatMemberJpaRepository)
        .findNextPageIds(USER_UUID, CURSOR_TIME, CHAT_UUID, PageRequest.of(0, limit));
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReplaceLastReadMessageIdForDeletedMessage() {
    when(chatMemberJpaRepository.replaceLastReadMessageIdForDeletedMessage(
            CHAT_UUID, MESSAGE_UUID, NEXT_MESSAGE_UUID))
        .thenReturn(2);

    int result =
        adapter.replaceLastReadMessageIdForDeletedMessage(chatId, messageId, nextMessageId);

    assertEquals(2, result);

    verify(chatMemberJpaRepository)
        .replaceLastReadMessageIdForDeletedMessage(CHAT_UUID, MESSAGE_UUID, NEXT_MESSAGE_UUID);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldReplaceLastReadMessageIdWithNullWhenNoReplacementExists() {
    when(chatMemberJpaRepository.replaceLastReadMessageIdForDeletedMessage(
            CHAT_UUID, MESSAGE_UUID, null))
        .thenReturn(1);

    int result = adapter.replaceLastReadMessageIdForDeletedMessage(chatId, messageId, null);

    assertEquals(1, result);

    verify(chatMemberJpaRepository)
        .replaceLastReadMessageIdForDeletedMessage(CHAT_UUID, MESSAGE_UUID, null);
    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldThrowExceptionWhenChatIdIsNull() {
    assertThrows(
        NullPointerException.class,
        () -> adapter.replaceLastReadMessageIdForDeletedMessage(null, messageId, nextMessageId));

    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  @Test
  void shouldThrowExceptionWhenCurrentMessageIdIsNull() {
    assertThrows(
        NullPointerException.class,
        () -> adapter.replaceLastReadMessageIdForDeletedMessage(chatId, null, nextMessageId));

    verifyNoMoreInteractions(chatMemberJpaRepository);
  }

  private ChatMemberJpaEntity createChatMemberEntity(
      UUID memberId, UserJpaEntity user, ChatRole role, UUID lastReadMessageId) {

    return new ChatMemberJpaEntity(memberId, user, role, JOINED_AT, lastReadMessageId);
  }

  private UserJpaEntity createUserEntity() {
    return new UserJpaEntity(
        USER_UUID,
        new HandleJpaEntity("usr0001"),
        new UsernameJpaEntity("Test User"),
        new EmailJpaEntity("user@example.com"),
        new PasswordJpaEntity("hashed-password"),
        Role.USER,
        CREATED_AT);
  }
}
