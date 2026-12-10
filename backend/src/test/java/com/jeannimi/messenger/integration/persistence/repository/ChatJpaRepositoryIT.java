package com.jeannimi.messenger.integration.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.out.persistence.entity.ChatJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.ChatMemberJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.repository.ChatJpaRepository;
import com.jeannimi.messenger.adapter.out.persistence.repository.ChatMemberJpaRepository;
import com.jeannimi.messenger.domain.chat.ChatRole;
import com.jeannimi.messenger.domain.chat.ChatType;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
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
class ChatJpaRepositoryIT extends AbstractPostgresIntegrationTest {

  private static final Instant BASE_TIME =
      Instant.parse("2026-01-01T10:00:00Z").truncatedTo(ChronoUnit.MICROS);

  @Autowired private ChatJpaRepository repository;

  @Autowired private ChatMemberJpaRepository chatMemberRepository;

  @Autowired private EntityManager entityManager;

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_chat_repository_it");
  }

  @Test
  void shouldSaveGroupChatWithMembers() {
    UserJpaEntity admin = createUser();
    UserJpaEntity firstMember = createUser();
    UserJpaEntity secondMember = createUser();

    ChatJpaEntity chat =
        createGroupChat("Test group", BASE_TIME, null, admin, firstMember, secondMember);

    repository.saveAndFlush(chat);
    entityManager.clear();

    ChatJpaEntity result = repository.findChatWithMembersById(chat.getId()).orElseThrow();

    assertThat(result.getType()).isEqualTo(ChatType.GROUP);
    assertThat(result.getName()).isEqualTo("Test group");
    assertThat(result.getPrivateKey()).isNull();
    assertThat(result.getMembers()).hasSize(3);

    assertThat(result.getMembers())
        .extracting(member -> member.getUser().getId())
        .containsExactlyInAnyOrder(admin.getId(), firstMember.getId(), secondMember.getId());

    assertThat(result.getMembers())
        .filteredOn(member -> member.getRole() == ChatRole.ADMIN)
        .hasSize(1);
  }

  @Test
  void shouldSavePrivateChatWithPrivateKey() {
    UserJpaEntity firstUser = createUser();
    UserJpaEntity secondUser = createUser();

    ChatJpaEntity chat = createPrivateChat(BASE_TIME, null, firstUser, secondUser);
    String privateKey = chat.getPrivateKey();

    repository.saveAndFlush(chat);
    entityManager.clear();

    ChatJpaEntity result = repository.findByPrivateKey(privateKey).orElseThrow();

    assertThat(result.getId()).isEqualTo(chat.getId());
    assertThat(result.getType()).isEqualTo(ChatType.PRIVATE);
    assertThat(result.getName()).isNull();
    assertThat(result.getPrivateKey()).isEqualTo(privateKey);
    assertThat(result.getMembers()).hasSize(2);

    assertThat(result.getMembers())
        .filteredOn(member -> member.getRole() == ChatRole.ADMIN)
        .hasSize(1);
  }

  @Test
  void shouldRejectDuplicatePrivateKey() {
    UserJpaEntity firstUser = createUser();
    UserJpaEntity secondUser = createUser();

    ChatJpaEntity first = createPrivateChat(BASE_TIME, null, firstUser, secondUser);

    ChatJpaEntity second =
        createPrivateChat(BASE_TIME.plusSeconds(10), null, firstUser, secondUser);

    assertThat(second.getPrivateKey()).isEqualTo(first.getPrivateKey());

    repository.saveAndFlush(first);

    assertThatThrownBy(() -> repository.saveAndFlush(second))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldFindChatWithMembersAndUsers() {
    UserJpaEntity admin = createUser();
    UserJpaEntity firstMember = createUser();
    UserJpaEntity secondMember = createUser();

    ChatJpaEntity chat =
        createGroupChat("Test group", BASE_TIME, null, admin, firstMember, secondMember);

    repository.saveAndFlush(chat);
    entityManager.clear();

    ChatJpaEntity result = repository.findChatWithMembersById(chat.getId()).orElseThrow();

    assertThat(result.getMembers()).hasSize(3);

    assertThat(result.getMembers())
        .extracting(member -> member.getUser().getId())
        .containsExactlyInAnyOrder(admin.getId(), firstMember.getId(), secondMember.getId());

    assertThat(result.getMembers())
        .extracting(member -> member.getUser().getUsername().getValue())
        .containsExactlyInAnyOrder(
            admin.getUsername().getValue(),
            firstMember.getUsername().getValue(),
            secondMember.getUsername().getValue());
  }

  @Test
  void shouldFindAllChatsByIdsWithMembers() {
    UserJpaEntity admin = createUser();
    UserJpaEntity firstMember = createUser();
    UserJpaEntity secondMember = createUser();

    ChatJpaEntity first =
        createGroupChat("First group", BASE_TIME, null, admin, firstMember, secondMember);

    ChatJpaEntity second =
        createGroupChat(
            "Second group", BASE_TIME.plusSeconds(10), null, admin, firstMember, secondMember);

    ChatJpaEntity third = createPrivateChat(BASE_TIME.plusSeconds(20), null, admin, firstMember);

    repository.saveAllAndFlush(List.of(first, second, third));
    entityManager.clear();

    List<ChatJpaEntity> result =
        repository.findAllByIdIn(List.of(first.getId(), second.getId(), third.getId()));

    assertThat(result).hasSize(3);

    assertThat(result)
        .extracting(ChatJpaEntity::getId)
        .containsExactlyInAnyOrder(first.getId(), second.getId(), third.getId());

    assertThat(result)
        .filteredOn(chat -> chat.getType() == ChatType.GROUP)
        .allSatisfy(chat -> assertThat(chat.getMembers()).hasSize(3));

    assertThat(result)
        .filteredOn(chat -> chat.getType() == ChatType.PRIVATE)
        .allSatisfy(chat -> assertThat(chat.getMembers()).hasSize(2));
  }

  @Test
  void shouldReturnChatsBelongingToUser() {
    UserJpaEntity user = createUser();
    UserJpaEntity anotherUser = createUser();

    ChatJpaEntity groupChat =
        createGroupChat("Group chat", BASE_TIME, null, user, createUser(), createUser());

    ChatJpaEntity privateChat =
        createPrivateChat(BASE_TIME.plusSeconds(10), null, user, createUser());

    ChatJpaEntity anotherUsersChat =
        createGroupChat(
            "Another group",
            BASE_TIME.plusSeconds(20),
            null,
            anotherUser,
            createUser(),
            createUser());

    repository.saveAllAndFlush(List.of(groupChat, privateChat, anotherUsersChat));
    entityManager.clear();

    List<UUID> result = chatMemberRepository.findFirstPageIds(user.getId(), PageRequest.of(0, 10));

    assertThat(result)
        .containsExactly(privateChat.getId(), groupChat.getId())
        .doesNotContain(anotherUsersChat.getId());
  }

  @Test
  void shouldReturnChatsOrderedByEffectiveChatTimeDescending() {
    UserJpaEntity user = createUser();

    ChatJpaEntity olderGroup =
        createGroupChat("Older group", BASE_TIME, null, user, createUser(), createUser());

    ChatJpaEntity newerPrivate =
        createPrivateChat(BASE_TIME.plusSeconds(10), BASE_TIME.plusSeconds(30), user, createUser());

    ChatJpaEntity middleGroup =
        createGroupChat(
            "Middle group", BASE_TIME.plusSeconds(20), null, user, createUser(), createUser());

    repository.saveAllAndFlush(List.of(olderGroup, newerPrivate, middleGroup));
    entityManager.clear();

    List<UUID> result = chatMemberRepository.findFirstPageIds(user.getId(), PageRequest.of(0, 10));

    assertThat(result)
        .containsExactly(newerPrivate.getId(), middleGroup.getId(), olderGroup.getId());
  }

  @Test
  void shouldReturnFirstAndNextPagesUsingCursorPagination() {
    UserJpaEntity user = createUser();

    ChatJpaEntity newestGroup =
        createGroupChat(
            "Newest group", BASE_TIME.plusSeconds(30), null, user, createUser(), createUser());

    ChatJpaEntity secondPrivate =
        createPrivateChat(BASE_TIME.plusSeconds(20), null, user, createUser());

    ChatJpaEntity thirdGroup =
        createGroupChat(
            "Third group", BASE_TIME.plusSeconds(10), null, user, createUser(), createUser());

    ChatJpaEntity oldestPrivate = createPrivateChat(BASE_TIME, null, user, createUser());

    repository.saveAllAndFlush(List.of(newestGroup, secondPrivate, thirdGroup, oldestPrivate));
    entityManager.clear();

    List<UUID> firstPage =
        chatMemberRepository.findFirstPageIds(user.getId(), PageRequest.of(0, 2));

    List<UUID> nextPage =
        chatMemberRepository.findNextPageIds(
            user.getId(),
            secondPrivate.getCreatedAt(),
            secondPrivate.getId(),
            PageRequest.of(0, 2));

    assertThat(firstPage).containsExactly(newestGroup.getId(), secondPrivate.getId());

    assertThat(nextPage).containsExactly(thirdGroup.getId(), oldestPrivate.getId());
  }

  @Test
  void shouldNotRepeatChatsBetweenPages() {
    UserJpaEntity user = createUser();

    ChatJpaEntity firstGroup =
        createGroupChat(
            "First group", BASE_TIME.plusSeconds(30), null, user, createUser(), createUser());

    ChatJpaEntity cursorPrivate =
        createPrivateChat(BASE_TIME.plusSeconds(20), null, user, createUser());

    ChatJpaEntity nextGroup =
        createGroupChat(
            "Next group", BASE_TIME.plusSeconds(10), null, user, createUser(), createUser());

    repository.saveAllAndFlush(List.of(firstGroup, cursorPrivate, nextGroup));
    entityManager.clear();

    List<UUID> firstPage =
        chatMemberRepository.findFirstPageIds(user.getId(), PageRequest.of(0, 2));

    List<UUID> nextPage =
        chatMemberRepository.findNextPageIds(
            user.getId(),
            cursorPrivate.getCreatedAt(),
            cursorPrivate.getId(),
            PageRequest.of(0, 2));

    assertThat(firstPage).containsExactly(firstGroup.getId(), cursorPrivate.getId());

    assertThat(nextPage).containsExactly(nextGroup.getId());

    assertThat(nextPage).doesNotContainAnyElementsOf(firstPage);
  }

  @Test
  void shouldDeleteChatWithDependentMembersAndMessages() {
    UserJpaEntity admin = createUser();
    UserJpaEntity firstMember = createUser();
    UserJpaEntity secondMember = createUser();

    ChatJpaEntity chat =
        createGroupChat("Test group", BASE_TIME, null, admin, firstMember, secondMember);

    repository.saveAndFlush(chat);

    UUID messageId = UUID.randomUUID();

    jdbcTemplate.update(
        """
        INSERT INTO messages (
            id, chat_id, sender_id, encrypted_content,
            created_at, type, file_attachment_id
        )
        VALUES (?, ?, ?, ?, ?, 'TEXT', NULL)
        """,
        messageId,
        chat.getId(),
        admin.getId(),
        "encrypted-test-content",
        Timestamp.from(BASE_TIME.plusSeconds(1)));

    jdbcTemplate.update(
        """
        UPDATE chat_members
        SET last_read_message_id = ?
        WHERE chat_id = ?
        """,
        messageId,
        chat.getId());

    assertThat(countRows("chat_members", chat.getId())).isEqualTo(3);
    assertThat(countRows("messages", chat.getId())).isEqualTo(1);

    repository.deleteById(chat.getId());
    repository.flush();

    assertThat(repository.findById(chat.getId())).isEmpty();

    assertThat(countRows("chat_members", chat.getId())).isZero();
    assertThat(countRows("messages", chat.getId())).isZero();
  }

  private ChatJpaEntity createGroupChat(
      String name,
      Instant createdAt,
      Instant lastMessageAt,
      UserJpaEntity admin,
      UserJpaEntity... members) {

    if (members.length < 2) {
      throw new IllegalArgumentException("Group chat must have at least three participants");
    }

    ChatJpaEntity chat =
        new ChatJpaEntity(UUID.randomUUID(), name, ChatType.GROUP, createdAt, lastMessageAt, null);

    chat.addMember(
        new ChatMemberJpaEntity(UUID.randomUUID(), admin, ChatRole.ADMIN, createdAt, null));

    for (UserJpaEntity user : members) {
      chat.addMember(
          new ChatMemberJpaEntity(UUID.randomUUID(), user, ChatRole.MEMBER, createdAt, null));
    }

    return chat;
  }

  private ChatJpaEntity createPrivateChat(
      Instant createdAt, Instant lastMessageAt, UserJpaEntity firstUser, UserJpaEntity secondUser) {

    String privateKey = createPrivateKey(firstUser.getId(), secondUser.getId());

    ChatJpaEntity chat =
        new ChatJpaEntity(
            UUID.randomUUID(), null, ChatType.PRIVATE, createdAt, lastMessageAt, privateKey);

    chat.addMember(
        new ChatMemberJpaEntity(UUID.randomUUID(), firstUser, ChatRole.ADMIN, createdAt, null));

    chat.addMember(
        new ChatMemberJpaEntity(UUID.randomUUID(), secondUser, ChatRole.MEMBER, createdAt, null));

    return chat;
  }

  private UserJpaEntity createUser() {
    UUID id = UUID.randomUUID();
    String handle = randomHandle();

    jdbcTemplate.update(
        """
        INSERT INTO users (
            id, handle, username, email, password_hash, role, created_at
        )
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """,
        id,
        handle,
        "test-user",
        id + "@example.test",
        "test-password-hash",
        "USER",
        Timestamp.from(BASE_TIME));

    return entityManager.find(UserJpaEntity.class, id);
  }

  private String randomHandle() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 7);
  }

  private String createPrivateKey(UUID firstUserId, UUID secondUserId) {
    return firstUserId.compareTo(secondUserId) < 0
        ? firstUserId + "_" + secondUserId
        : secondUserId + "_" + firstUserId;
  }

  private int countRows(String table, UUID chatId) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM " + table + " WHERE chat_id = ?", Integer.class, chatId);
  }
}
