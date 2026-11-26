package com.jeannimi.messenger.adapter.out.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest(properties = {"spring.jpa.show-sql=false"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class ChatMemberJpaRepositoryIT {

  private static final Instant BASE_TIME =
      Instant.parse("2026-01-01T10:00:00Z").truncatedTo(ChronoUnit.MICROS);

  @Container
  static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:16-alpine")
          .withDatabaseName("messenger_test")
          .withUsername("test")
          .withPassword("test");

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }

  @Autowired private ChatMemberJpaRepository repository;
  @Autowired private JdbcTemplate jdbcTemplate;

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
