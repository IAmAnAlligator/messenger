package com.jeannimi.messenger.integration.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.out.persistence.repository.ChatMemberJpaRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@DataJpaTest(
    properties = {
      "spring.jpa.show-sql=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ChatMemberJpaRepositoryIT extends AbstractPostgresIntegrationTest {

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_chat_member_it");
  }

  private static final Instant BASE_TIME =
      Instant.parse("2026-01-01T10:00:00Z").truncatedTo(ChronoUnit.MICROS);

  @Autowired private ChatMemberJpaRepository repository;

  private UUID userId;

  @BeforeEach
  void setUp() {
    userId = insertUser();
  }

  @Test
  void shouldReturnFirstPageOrderedByEffectiveChatTimeDescending() {
    UUID older = insertChat(userId, BASE_TIME, null);
    UUID newer = insertChat(userId, BASE_TIME.plusSeconds(20), null);
    UUID middle = insertChat(userId, BASE_TIME.plusSeconds(10), null);

    List<UUID> result = repository.findFirstPageIds(userId, PageRequest.of(0, 10));

    assertThat(result).containsExactly(newer, middle, older);
  }

  @Test
  void shouldSortByLastMessageAtWhenItIsPresent() {
    UUID createdLater = insertChat(userId, BASE_TIME.plusSeconds(30), null);
    UUID messageUpdated = insertChat(userId, BASE_TIME, BASE_TIME.plusSeconds(60));

    List<UUID> result = repository.findFirstPageIds(userId, PageRequest.of(0, 10));

    assertThat(result.indexOf(messageUpdated)).isLessThan(result.indexOf(createdLater));
  }

  @Test
  void shouldUseChatIdAsDescendingTieBreaker() {
    Instant sameTime = BASE_TIME.plusSeconds(100);
    UUID lowerId = UUID.fromString("00000000-0000-0000-0000-000000000001");
    UUID higherId = UUID.fromString("00000000-0000-0000-0000-000000000002");

    insertChat(userId, sameTime, null, lowerId);
    insertChat(userId, sameTime, null, higherId);

    List<UUID> result = repository.findFirstPageIds(userId, PageRequest.of(0, 10));

    assertThat(result.indexOf(higherId)).isLessThan(result.indexOf(lowerId));
  }

  @Test
  void shouldReturnNextPageStrictlyAfterCursor() {
    insertChat(userId, BASE_TIME.plusSeconds(30), null);
    UUID second = insertChat(userId, BASE_TIME.plusSeconds(20), null);
    UUID third = insertChat(userId, BASE_TIME.plusSeconds(10), null);
    UUID fourth = insertChat(userId, BASE_TIME, null);

    List<UUID> firstPage = repository.findFirstPageIds(userId, PageRequest.of(0, 2));
    List<UUID> nextPage =
        repository.findNextPageIds(userId, BASE_TIME.plusSeconds(20), second, PageRequest.of(0, 2));

    assertThat(firstPage).hasSize(2);
    assertThat(nextPage).containsExactly(third, fourth);
  }

  @Test
  void shouldNotRepeatCursorRecordOnNextPage() {
    insertChat(userId, BASE_TIME.plusSeconds(30), null);
    UUID cursorId = insertChat(userId, BASE_TIME.plusSeconds(20), null);
    UUID nextId = insertChat(userId, BASE_TIME.plusSeconds(10), null);

    List<UUID> firstPage = repository.findFirstPageIds(userId, PageRequest.of(0, 2));
    List<UUID> nextPage =
        repository.findNextPageIds(
            userId, BASE_TIME.plusSeconds(20), cursorId, PageRequest.of(0, 2));

    assertThat(firstPage).contains(cursorId);
    assertThat(nextPage).containsExactly(nextId);
    assertThat(nextPage).doesNotContainAnyElementsOf(firstPage);
  }

  @Test
  void shouldRespectRequestedLimit() {
    insertChat(userId, BASE_TIME.plusSeconds(30), null);
    insertChat(userId, BASE_TIME.plusSeconds(20), null);
    insertChat(userId, BASE_TIME.plusSeconds(10), null);

    assertThat(repository.findFirstPageIds(userId, PageRequest.of(0, 2))).hasSize(2);
  }

  @Test
  void shouldReturnEmptyListWhenThereAreNoChatsAfterCursor() {
    UUID onlyChat = insertChat(userId, BASE_TIME, null);

    List<UUID> result =
        repository.findNextPageIds(userId, BASE_TIME, onlyChat, PageRequest.of(0, 10));

    assertThat(result).isEmpty();
  }

  @Test
  void shouldNotReturnChatsBelongingOnlyToAnotherUser() {
    UUID anotherUserId = insertUser();
    UUID anotherUsersChat = insertChat(anotherUserId, BASE_TIME.plusSeconds(100), null);
    UUID ownChat = insertChat(userId, BASE_TIME, null);

    List<UUID> result = repository.findFirstPageIds(userId, PageRequest.of(0, 10));

    assertThat(result).containsExactly(ownChat).doesNotContain(anotherUsersChat);
  }

  @Test
  void shouldUpdateLastReadMessageIdWhenCurrentValueIsNull() {
    UUID chatId = insertChat(userId, BASE_TIME, null);
    UUID messageId = insertMessage(chatId, userId, BASE_TIME.plusSeconds(1));

    int updated = repository.updateLastReadMessageId(chatId, userId, messageId);

    assertThat(updated).isEqualTo(1);
    assertThat(findLastReadMessageId(chatId, userId)).isEqualTo(messageId);
  }

  @Test
  void shouldAdvanceLastReadMessageIdToLaterMessage() {
    UUID chatId = insertChat(userId, BASE_TIME, null);

    UUID firstMessage = insertMessage(chatId, userId, BASE_TIME.plusSeconds(1));

    UUID secondMessage = insertMessage(chatId, userId, BASE_TIME.plusSeconds(2));

    repository.updateLastReadMessageId(chatId, userId, firstMessage);

    int updated = repository.updateLastReadMessageId(chatId, userId, secondMessage);

    assertThat(updated).isEqualTo(1);
    assertThat(findLastReadMessageId(chatId, userId)).isEqualTo(secondMessage);
  }

  @Test
  void shouldNotMoveLastReadMessageIdBackward() {
    UUID chatId = insertChat(userId, BASE_TIME, null);

    UUID firstMessage = insertMessage(chatId, userId, BASE_TIME.plusSeconds(1));

    UUID secondMessage = insertMessage(chatId, userId, BASE_TIME.plusSeconds(2));

    repository.updateLastReadMessageId(chatId, userId, secondMessage);

    int updated = repository.updateLastReadMessageId(chatId, userId, firstMessage);

    assertThat(updated).isZero();
    assertThat(findLastReadMessageId(chatId, userId)).isEqualTo(secondMessage);
  }

  @Test
  void shouldNotUpdateLastReadMessageIdForMessageFromAnotherChat() {
    UUID firstChat = insertChat(userId, BASE_TIME, null);
    UUID secondChat = insertChat(userId, BASE_TIME.plusSeconds(10), null);

    UUID messageId = insertMessage(secondChat, userId, BASE_TIME.plusSeconds(11));

    int updated = repository.updateLastReadMessageId(firstChat, userId, messageId);

    assertThat(updated).isZero();
    assertThat(findLastReadMessageId(firstChat, userId)).isNull();
  }

  @Test
  void shouldNotUpdateLastReadMessageIdWhenMessageIsAlreadyRead() {
    UUID chatId = insertChat(userId, BASE_TIME, null);

    UUID messageId = insertMessage(chatId, userId, BASE_TIME.plusSeconds(1));

    repository.updateLastReadMessageId(chatId, userId, messageId);

    int updated = repository.updateLastReadMessageId(chatId, userId, messageId);

    assertThat(updated).isZero();
    assertThat(findLastReadMessageId(chatId, userId)).isEqualTo(messageId);
  }

  @Test
  void shouldReplaceLastReadMessageIdWhenReferencedMessageIsDeleted() {
    UUID chatId = insertChat(userId, BASE_TIME, null);

    UUID previousMessage = insertMessage(chatId, userId, BASE_TIME.plusSeconds(1));

    UUID deletedMessage = insertMessage(chatId, userId, BASE_TIME.plusSeconds(2));

    repository.updateLastReadMessageId(chatId, userId, deletedMessage);

    int updated =
        repository.replaceLastReadMessageIdForDeletedMessage(
            chatId, deletedMessage, previousMessage);

    assertThat(updated).isEqualTo(1);
    assertThat(findLastReadMessageId(chatId, userId)).isEqualTo(previousMessage);
  }

  @Test
  void shouldClearLastReadMessageIdWhenThereIsNoPreviousMessage() {
    UUID chatId = insertChat(userId, BASE_TIME, null);

    UUID messageId = insertMessage(chatId, userId, BASE_TIME.plusSeconds(1));

    repository.updateLastReadMessageId(chatId, userId, messageId);

    int updated = repository.replaceLastReadMessageIdForDeletedMessage(chatId, messageId, null);

    assertThat(updated).isEqualTo(1);
    assertThat(findLastReadMessageId(chatId, userId)).isNull();
  }

  private UUID insertMessage(UUID chatId, UUID senderId, Instant createdAt) {
    UUID messageId = UUID.randomUUID();

    jdbcTemplate.update(
        """
        INSERT INTO messages (
            id, chat_id, sender_id, encrypted_content, created_at, type, file_attachment_id
        )
        VALUES (?, ?, ?, ?, ?, 'TEXT', NULL)
        """,
        messageId,
        chatId,
        senderId,
        "encrypted-test-content",
        Timestamp.from(createdAt));

    return messageId;
  }

  private UUID findLastReadMessageId(UUID chatId, UUID memberUserId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT last_read_message_id
        FROM chat_members
        WHERE chat_id = ? AND user_id = ?
        """,
        UUID.class,
        chatId,
        memberUserId);
  }

  private UUID insertUser() {
    UUID id = UUID.randomUUID();
    String handle = UUID.randomUUID().toString().replace("-", "").substring(0, 7);

    jdbcTemplate.update(
        """
        INSERT INTO users (id, handle, username, email, password_hash, role, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """,
        id,
        handle,
        "test-user",
        id + "@example.test",
        "test-password-hash",
        "USER",
        Timestamp.from(BASE_TIME));

    return id;
  }

  private UUID insertChat(UUID memberUserId, Instant createdAt, Instant lastMessageAt) {
    return insertChat(memberUserId, createdAt, lastMessageAt, UUID.randomUUID());
  }

  private UUID insertChat(
      UUID memberUserId, Instant createdAt, Instant lastMessageAt, UUID chatId) {

    jdbcTemplate.update(
        """
        INSERT INTO chats (id, name, type, created_at, last_message_at, private_key, version)
        VALUES (?, ?, 'GROUP', ?, ?, NULL, 0)
        """,
        chatId,
        "test-chat",
        Timestamp.from(createdAt),
        lastMessageAt != null ? Timestamp.from(lastMessageAt) : null);

    jdbcTemplate.update(
        """
        INSERT INTO chat_members (id, chat_id, user_id, role, joined_at, last_read_message_id)
        VALUES (?, ?, ?, 'ADMIN', ?, NULL)
        """,
        UUID.randomUUID(),
        chatId,
        memberUserId,
        Timestamp.from(createdAt));

    return chatId;
  }
}
