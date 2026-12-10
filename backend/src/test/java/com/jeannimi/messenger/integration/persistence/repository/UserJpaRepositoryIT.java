package com.jeannimi.messenger.integration.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.repository.UserJpaRepository;
import com.jeannimi.messenger.domain.user.Role;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@DataJpaTest(
    properties = {
      "spring.jpa.show-sql=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserJpaRepositoryIT extends AbstractPostgresIntegrationTest {

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_user_it");
  }

  private static final Instant BASE_TIME = Instant.parse("2026-01-01T10:00:00Z");

  @Autowired private UserJpaRepository repository;

  @Test
  void shouldSaveUserAndReadItBack() {
    UserJpaEntity user = createUser();

    repository.saveAndFlush(user);

    UserJpaEntity result = repository.findById(user.getId()).orElseThrow();

    assertThat(result.getId()).isEqualTo(user.getId());
    assertThat(result.getHandle().getValue()).isEqualTo(user.getHandle().getValue());
    assertThat(result.getUsername().getValue()).isEqualTo(user.getUsername().getValue());
    assertThat(result.getEmail().getValue()).isEqualTo(user.getEmail().getValue());
    assertThat(result.getPassword().getValue()).isEqualTo(user.getPassword().getValue());
    assertThat(result.getRole()).isEqualTo(user.getRole());
    assertThat(result.getCreatedAt()).isEqualTo(user.getCreatedAt());
  }

  @Test
  void shouldFindUserById() {
    UserJpaEntity user = createUser();

    repository.saveAndFlush(user);

    assertThat(repository.findById(user.getId()))
        .isPresent()
        .get()
        .extracting(UserJpaEntity::getId)
        .isEqualTo(user.getId());
  }

  @Test
  void shouldFindUserByEmail() {
    UserJpaEntity user = createUser("test-user", "test@example.test", randomHandle());

    repository.saveAndFlush(user);

    assertThat(repository.findByEmail_Value("test@example.test"))
        .isPresent()
        .get()
        .extracting(UserJpaEntity::getId)
        .isEqualTo(user.getId());
  }

  @Test
  void shouldFindUserByUniqueHandle() {
    UserJpaEntity user = createUser();

    repository.saveAndFlush(user);

    assertThat(repository.findAll())
        .filteredOn(u -> u.getHandle().getValue().equals(user.getHandle().getValue()))
        .hasSize(1);
  }

  @Test
  void shouldRejectDuplicateEmailIgnoringCase() {
    UserJpaEntity first = createUser("first-user", "test@example.test", randomHandle());

    UserJpaEntity second = createUser("second-user", "TEST@EXAMPLE.TEST", randomHandle());

    repository.saveAndFlush(first);

    assertThatThrownBy(() -> repository.saveAndFlush(second))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldRejectDuplicateHandle() {
    String handle = randomHandle();

    UserJpaEntity first = createUser("first-user", "first@example.test", handle);

    UserJpaEntity second = createUser("second-user", "second@example.test", handle);

    repository.saveAndFlush(first);

    assertThatThrownBy(() -> repository.saveAndFlush(second))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldAllowDuplicateUsernames() {
    String username = "test-user";

    UserJpaEntity first = createUser(username, "first@example.test", randomHandle());

    UserJpaEntity second = createUser(username, "second@example.test", randomHandle());

    repository.saveAndFlush(first);
    repository.saveAndFlush(second);

    Integer count =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM users WHERE username = ?", Integer.class, username);

    assertThat(count).isEqualTo(2);
  }

  @Test
  void shouldDeleteUserWithoutReferences() {
    UserJpaEntity user = createUser();

    repository.saveAndFlush(user);

    repository.deleteById(user.getId());
    repository.flush();

    assertThat(repository.findById(user.getId())).isEmpty();
  }

  @Test
  void shouldRejectDeletingUserReferencedByChatMember() {
    UserJpaEntity user = createUser();

    repository.saveAndFlush(user);

    UUID chatId = insertChat();
    insertChatMember(chatId, user.getId());

    assertThatThrownBy(
            () -> {
              repository.deleteById(user.getId());
              repository.flush();
            })
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldRejectDeletingUserReferencedByMessage() {
    UserJpaEntity user = createUser();

    repository.saveAndFlush(user);

    UUID chatId = insertChat();
    insertMessage(chatId, user.getId());

    assertThatThrownBy(
            () -> {
              repository.deleteById(user.getId());
              repository.flush();
            })
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private UserJpaEntity createUser() {
    return createUser("test-user", randomEmail(), randomHandle());
  }

  private UserJpaEntity createUser(String username, String email, String handle) {
    return new UserJpaEntity(
        UUID.randomUUID(),
        new HandleJpaEntity(handle),
        new UsernameJpaEntity(username),
        new EmailJpaEntity(email),
        new PasswordJpaEntity("test-password-hash"),
        Role.USER,
        BASE_TIME);
  }

  private UUID insertChat() {
    UUID chatId = UUID.randomUUID();

    jdbcTemplate.update(
        """
        INSERT INTO chats (
            id, name, type, created_at, last_message_at, private_key, version
        )
        VALUES (?, ?, 'GROUP', ?, NULL, NULL, 0)
        """,
        chatId,
        "test-chat",
        Timestamp.from(BASE_TIME));

    return chatId;
  }

  private void insertChatMember(UUID chatId, UUID userId) {
    jdbcTemplate.update(
        """
        INSERT INTO chat_members (
            id, chat_id, user_id, role, joined_at, last_read_message_id
        )
        VALUES (?, ?, ?, 'MEMBER', ?, NULL)
        """,
        UUID.randomUUID(),
        chatId,
        userId,
        Timestamp.from(BASE_TIME));
  }

  private void insertMessage(UUID chatId, UUID senderId) {
    jdbcTemplate.update(
        """
        INSERT INTO messages (
            id, chat_id, sender_id, encrypted_content,
            created_at, type, file_attachment_id
        )
        VALUES (?, ?, ?, ?, ?, 'TEXT', NULL)
        """,
        UUID.randomUUID(),
        chatId,
        senderId,
        "encrypted-test-content",
        Timestamp.from(BASE_TIME));
  }

  private String randomEmail() {
    return UUID.randomUUID() + "@example.test";
  }

  private String randomHandle() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 7);
  }
}
