package com.jeannimi.messenger.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.application.message.service.MessageService;
import com.jeannimi.messenger.application.outbox.OutboxCreateData;
import com.jeannimi.messenger.application.port.out.repository.OutboxRepositoryPort;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=false",
      "file-storage.cleanup.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
class MessageOutboxIntegrationIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY =
      TestStorage.createFor(MessageOutboxIntegrationIT.class);

  private static final String DEFERRED_TRIGGER = "trg_test_fail_message_insert";

  private static final UUID SENDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final UUID RECIPIENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

  private static final UUID CHAT_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

  private static final UUID SENDER_MEMBER_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000004");

  private static final UUID RECIPIENT_MEMBER_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000005");

  @Autowired private MessageService messageService;

  @MockitoSpyBean private OutboxRepositoryPort outboxRepositoryPort;

  private TestChatFixture fixture;

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_message_outbox_it");

    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();

    fixture = createPrivateChatFixture();
  }

  @AfterEach
  void tearDown() {
    dropDeferredMessageTrigger();
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(MessageOutboxIntegrationIT.class);
  }

  @Test
  void shouldSaveMessageAndOutboxEventInSameTransaction() {
    // when
    messageService.sendMessage(
        new ChatId(fixture.chatId()), new UserId(fixture.senderId()), "Hello");

    // then
    assertThat(countMessages(fixture.chatId())).isEqualTo(1);
    assertThat(countOutboxEvents()).isEqualTo(1);
  }

  @Test
  void shouldRollbackMessageWhenOutboxEventSavingFails() {
    // given
    doThrow(new RuntimeException("Outbox persistence failure"))
        .when(outboxRepositoryPort)
        .save(any(OutboxCreateData.class));

    // when
    assertThatThrownBy(
            () ->
                messageService.sendMessage(
                    new ChatId(fixture.chatId()), new UserId(fixture.senderId()), "Hello"))
        .isInstanceOf(RuntimeException.class);

    // then
    assertThat(countMessages(fixture.chatId())).isZero();
    assertThat(countOutboxEvents()).isZero();
  }

  @Test
  void shouldRollbackOutboxEventWhenMessageTransactionFailsAtCommit() {
    // given
    createDeferredMessageFailureTrigger();

    // when
    assertThatThrownBy(
            () ->
                messageService.sendMessage(
                    new ChatId(fixture.chatId()), new UserId(fixture.senderId()), "Hello"))
        .isInstanceOf(RuntimeException.class);

    // then
    assertThat(countMessages(fixture.chatId())).isZero();
    assertThat(countOutboxEvents()).isZero();
  }

  private TestChatFixture createPrivateChatFixture() {
    insertUser(SENDER_ID, "sender1", "sender", "sender@example.com");
    insertUser(RECIPIENT_ID, "user002", "recipient", "recipient@example.com");

    insertPrivateChat();

    insertChatMember(SENDER_MEMBER_ID, CHAT_ID, SENDER_ID, "ADMIN");
    insertChatMember(RECIPIENT_MEMBER_ID, CHAT_ID, RECIPIENT_ID, "MEMBER");

    return new TestChatFixture(CHAT_ID, SENDER_ID);
  }

  private void insertUser(UUID id, String handle, String username, String email) {

    jdbcTemplate.update(
        """
        INSERT INTO users (
            id,
            handle,
            username,
            email,
            password_hash,
            role,
            created_at
        )
        VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
        """,
        id,
        handle,
        username,
        email,
        "$2a$10$testPasswordHash",
        "USER");
  }

  private void insertPrivateChat() {
    jdbcTemplate.update(
        """
        INSERT INTO chats (
            id,
            name,
            type,
            created_at,
            last_message_at,
            private_key,
            version
        )
        VALUES (?, NULL, 'PRIVATE', CURRENT_TIMESTAMP, NULL, ?, 0)
        """,
        CHAT_ID,
        SENDER_ID + "_" + RECIPIENT_ID);
  }

  private void insertChatMember(UUID memberId, UUID chatId, UUID userId, String role) {

    jdbcTemplate.update(
        """
        INSERT INTO chat_members (
            id,
            chat_id,
            user_id,
            role,
            joined_at,
            last_read_message_id
        )
        VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, NULL)
        """,
        memberId,
        chatId,
        userId,
        role);
  }

  private long countMessages(UUID chatId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM messages
        WHERE chat_id = ?
        """,
        Long.class,
        chatId);
  }

  private long countOutboxEvents() {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM outbox_events
        """, Long.class);
  }

  private void createDeferredMessageFailureTrigger() {
    jdbcTemplate.execute(
        """
        CREATE OR REPLACE FUNCTION test_fail_message_insert()
        RETURNS TRIGGER AS $$
        BEGIN
            RAISE EXCEPTION 'Forced deferred message insert failure';
        END;
        $$ LANGUAGE plpgsql
        """);

    jdbcTemplate.execute(
        """
        CREATE CONSTRAINT TRIGGER trg_test_fail_message_insert
        AFTER INSERT ON messages
        DEFERRABLE INITIALLY DEFERRED
        FOR EACH ROW
        EXECUTE FUNCTION test_fail_message_insert()
        """);
  }

  private void dropDeferredMessageTrigger() {
    jdbcTemplate.execute("DROP TRIGGER IF EXISTS " + DEFERRED_TRIGGER + " ON messages");

    jdbcTemplate.execute("DROP FUNCTION IF EXISTS test_fail_message_insert()");
  }

  private record TestChatFixture(UUID chatId, UUID senderId) {}
}
