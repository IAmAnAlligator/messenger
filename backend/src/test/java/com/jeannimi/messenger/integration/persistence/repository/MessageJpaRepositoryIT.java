package com.jeannimi.messenger.integration.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.out.persistence.entity.ChatJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.FileAttachmentJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.MessageJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.projection.LastMessageProjection;
import com.jeannimi.messenger.adapter.out.persistence.projection.LastMessageStatusProjection;
import com.jeannimi.messenger.adapter.out.persistence.projection.UnreadCountProjection;
import com.jeannimi.messenger.adapter.out.persistence.repository.MessageJpaRepository;
import com.jeannimi.messenger.domain.message.MessageType;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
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
class MessageJpaRepositoryIT extends AbstractPostgresIntegrationTest {

  private static final Instant BASE_TIME = Instant.parse("2026-01-01T10:00:00Z");

  private static final UUID FIRST_MESSAGE_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final UUID SECOND_MESSAGE_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000002");

  private static final UUID THIRD_MESSAGE_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000003");

  @Autowired private MessageJpaRepository messageRepository;

  @Autowired private EntityManager entityManager;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_message_repository_it");
  }

  @Test
  void shouldSaveTextMessage() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    MessageJpaEntity message =
        new MessageJpaEntity(
            UUID.randomUUID(),
            chat,
            sender,
            "encrypted-content",
            BASE_TIME,
            MessageType.TEXT,
            null);

    MessageJpaEntity saved = messageRepository.saveAndFlush(message);

    entityManager.clear();

    MessageJpaEntity actual = messageRepository.findById(saved.getId()).orElseThrow();

    assertThat(actual.getId()).isEqualTo(saved.getId());
    assertThat(actual.getChat().getId()).isEqualTo(chat.getId());
    assertThat(actual.getSender().getId()).isEqualTo(sender.getId());
    assertThat(actual.getEncryptedContent()).isEqualTo("encrypted-content");
    assertThat(actual.getCreatedAt()).isEqualTo(BASE_TIME);
    assertThat(actual.getType()).isEqualTo(MessageType.TEXT);
    assertThat(actual.getAttachment()).isNull();
  }

  @Test
  void shouldSaveFileMessage() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    FileAttachmentJpaEntity attachment =
        new FileAttachmentJpaEntity(
            UUID.randomUUID(),
            "document.pdf",
            UUID.randomUUID() + ".enc",
            "application/pdf",
            1024L,
            null,
            BASE_TIME);

    MessageJpaEntity message =
        new MessageJpaEntity(
            UUID.randomUUID(), chat, sender, null, BASE_TIME, MessageType.FILE, attachment);

    MessageJpaEntity saved = messageRepository.saveAndFlush(message);

    entityManager.clear();

    MessageJpaEntity actual = messageRepository.findById(saved.getId()).orElseThrow();

    assertThat(actual.getType()).isEqualTo(MessageType.FILE);
    assertThat(actual.getEncryptedContent()).isNull();
    assertThat(actual.getAttachment()).isNotNull();
    assertThat(actual.getAttachment().getId()).isEqualTo(attachment.getId());
    assertThat(actual.getAttachment().getOriginalFileName()).isEqualTo("document.pdf");
    assertThat(actual.getAttachment().getContentType()).isEqualTo("application/pdf");
    assertThat(actual.getAttachment().getSize()).isEqualTo(1024L);
  }

  @Test
  void shouldRejectTextMessageWithoutContent() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    assertThatThrownBy(
            () ->
                insertMessage(
                    UUID.randomUUID(), chat.getId(), sender.getId(), null, BASE_TIME, "TEXT", null))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldRejectTextMessageWithAttachment() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());
    UUID attachmentId = insertAttachment();

    assertThatThrownBy(
            () ->
                insertMessage(
                    UUID.randomUUID(),
                    chat.getId(),
                    sender.getId(),
                    "encrypted-content",
                    BASE_TIME,
                    "TEXT",
                    attachmentId))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldRejectFileMessageWithoutAttachment() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    assertThatThrownBy(
            () ->
                insertMessage(
                    UUID.randomUUID(), chat.getId(), sender.getId(), null, BASE_TIME, "FILE", null))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldRejectFileMessageWithContent() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());
    UUID attachmentId = insertAttachment();

    assertThatThrownBy(
            () ->
                insertMessage(
                    UUID.randomUUID(),
                    chat.getId(),
                    sender.getId(),
                    "encrypted-content",
                    BASE_TIME,
                    "FILE",
                    attachmentId))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldRejectUnsupportedMessageType() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    assertThatThrownBy(
            () ->
                insertMessage(
                    UUID.randomUUID(),
                    chat.getId(),
                    sender.getId(),
                    "content",
                    BASE_TIME,
                    "IMAGE",
                    null))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldFindAllMessagesByChatId() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());
    ChatJpaEntity anotherChat = createPrivateChat(createUser(), createUser());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);
    insertTextMessage(SECOND_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME.plusSeconds(1));
    insertTextMessage(THIRD_MESSAGE_ID, anotherChat.getId(), sender.getId(), BASE_TIME);

    List<MessageJpaEntity> messages = messageRepository.findAllByChat_Id(chat.getId());

    assertThat(messages)
        .extracting(MessageJpaEntity::getId)
        .containsExactlyInAnyOrder(FIRST_MESSAGE_ID, SECOND_MESSAGE_ID);
  }

  @Test
  void shouldFindMessagesByIdAndChatId() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());
    ChatJpaEntity anotherChat = createPrivateChat(createUser(), createUser());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);

    assertThat(messageRepository.findByIdAndChatId(FIRST_MESSAGE_ID, chat.getId()))
        .isPresent()
        .get()
        .extracting(MessageJpaEntity::getId)
        .isEqualTo(FIRST_MESSAGE_ID);

    assertThat(messageRepository.findByIdAndChatId(FIRST_MESSAGE_ID, anotherChat.getId()))
        .isEmpty();
  }

  @Test
  void shouldFindMessagesWithSender() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createGroupChat(sender, createUser(), createUser());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);

    List<MessageJpaEntity> messages =
        messageRepository.findWithSenderByChatId(chat.getId(), PageRequest.of(0, 10));

    assertThat(messages).hasSize(1);
    assertThat(messages.getFirst().getSender().getId()).isEqualTo(sender.getId());
  }

  @Test
  void shouldReturnFirstAndNextPagesUsingCursorPagination() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);
    insertTextMessage(SECOND_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);
    insertTextMessage(THIRD_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);

    List<MessageJpaEntity> firstPage =
        messageRepository.findWithSenderByChatId(chat.getId(), PageRequest.of(0, 2));

    assertThat(firstPage)
        .extracting(MessageJpaEntity::getId)
        .containsExactly(THIRD_MESSAGE_ID, SECOND_MESSAGE_ID);

    MessageJpaEntity cursor = firstPage.getLast();

    List<MessageJpaEntity> nextPage =
        messageRepository.findWithSenderByChatIdAndCursor(
            chat.getId(), cursor.getCreatedAt(), cursor.getId(), PageRequest.of(0, 2));

    assertThat(nextPage).extracting(MessageJpaEntity::getId).containsExactly(FIRST_MESSAGE_ID);
  }

  @Test
  void shouldNotRepeatMessagesBetweenPages() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);
    insertTextMessage(SECOND_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);
    insertTextMessage(THIRD_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);

    List<MessageJpaEntity> firstPage =
        messageRepository.findWithSenderByChatId(chat.getId(), PageRequest.of(0, 2));

    MessageJpaEntity cursor = firstPage.getLast();

    List<MessageJpaEntity> nextPage =
        messageRepository.findWithSenderByChatIdAndCursor(
            chat.getId(), cursor.getCreatedAt(), cursor.getId(), PageRequest.of(0, 2));

    assertThat(firstPage)
        .extracting(MessageJpaEntity::getId)
        .doesNotContainAnyElementsOf(nextPage.stream().map(MessageJpaEntity::getId).toList());
  }

  @Test
  void shouldReturnMessagesOrderedByCreatedAtAndIdDescending() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);
    insertTextMessage(THIRD_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);
    insertTextMessage(SECOND_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME.plusSeconds(1));

    List<MessageJpaEntity> messages =
        messageRepository.findWithSenderByChatId(chat.getId(), PageRequest.of(0, 10));

    assertThat(messages)
        .extracting(MessageJpaEntity::getId)
        .containsExactly(SECOND_MESSAGE_ID, THIRD_MESSAGE_ID, FIRST_MESSAGE_ID);
  }

  @Test
  void shouldFindLastMessageForEachChat() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity groupChat = createGroupChat(sender, createUser(), createUser());
    ChatJpaEntity privateChat = createPrivateChat(sender, createUser());

    insertTextMessage(FIRST_MESSAGE_ID, groupChat.getId(), sender.getId(), BASE_TIME);
    insertTextMessage(
        SECOND_MESSAGE_ID, groupChat.getId(), sender.getId(), BASE_TIME.plusSeconds(1));
    insertTextMessage(THIRD_MESSAGE_ID, privateChat.getId(), sender.getId(), BASE_TIME);

    List<LastMessageProjection> projections =
        messageRepository.findLastMessagesByChatIds(
            List.of(groupChat.getId(), privateChat.getId()));

    Map<UUID, LastMessageProjection> result =
        projections.stream()
            .collect(Collectors.toMap(LastMessageProjection::getChatId, Function.identity()));

    assertThat(result).hasSize(2);

    assertThat(result.get(groupChat.getId()).getMessageId()).isEqualTo(SECOND_MESSAGE_ID);
    assertThat(result.get(groupChat.getId()).getSenderId()).isEqualTo(sender.getId());
    assertThat(result.get(groupChat.getId()).getEncryptedContent()).isEqualTo("encrypted");
    assertThat(result.get(groupChat.getId()).getCreatedAt()).isEqualTo(BASE_TIME.plusSeconds(1));

    assertThat(result.get(privateChat.getId()).getMessageId()).isEqualTo(THIRD_MESSAGE_ID);
  }

  @Test
  void shouldReturnLastMessageAttachmentContentType() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    UUID attachmentId = insertAttachment("image/png");

    insertMessage(
        FIRST_MESSAGE_ID, chat.getId(), sender.getId(), null, BASE_TIME, "FILE", attachmentId);

    List<LastMessageProjection> projections =
        messageRepository.findLastMessagesByChatIds(List.of(chat.getId()));

    assertThat(projections).hasSize(1);
    assertThat(projections.getFirst().getAttachmentContentType()).isEqualTo("image/png");
    assertThat(projections.getFirst().getEncryptedContent()).isNull();
  }

  @Test
  void shouldFindAttachmentsByChatId() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());
    ChatJpaEntity anotherChat = createPrivateChat(createUser(), createUser());

    UUID firstAttachmentId = insertAttachment();
    UUID secondAttachmentId = insertAttachment();

    insertMessage(
        FIRST_MESSAGE_ID, chat.getId(), sender.getId(), null, BASE_TIME, "FILE", firstAttachmentId);

    insertMessage(
        SECOND_MESSAGE_ID,
        anotherChat.getId(),
        sender.getId(),
        null,
        BASE_TIME,
        "FILE",
        secondAttachmentId);

    List<FileAttachmentJpaEntity> attachments =
        messageRepository.findAttachmentsByChatId(chat.getId());

    assertThat(attachments)
        .extracting(FileAttachmentJpaEntity::getId)
        .containsExactly(firstAttachmentId);
  }

  @Test
  void shouldCountUnreadMessagesWhenLastReadMessageIsNull() {
    UserJpaEntity user = createUser();
    UserJpaEntity anotherUser = createUser();
    ChatJpaEntity chat = createPrivateChat(user, anotherUser);

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), anotherUser.getId(), BASE_TIME);
    insertTextMessage(
        SECOND_MESSAGE_ID, chat.getId(), anotherUser.getId(), BASE_TIME.plusSeconds(1));
    insertTextMessage(THIRD_MESSAGE_ID, chat.getId(), user.getId(), BASE_TIME.plusSeconds(2));

    List<UnreadCountProjection> projections =
        messageRepository.findUnreadCounts(user.getId(), List.of(chat.getId()));

    assertThat(projections)
        .singleElement()
        .satisfies(
            projection -> {
              assertThat(projection.getChatId()).isEqualTo(chat.getId());
              assertThat(projection.getUnreadCount()).isEqualTo(2);
            });
  }

  @Test
  void shouldCountOnlyMessagesAfterLastReadMessage() {
    UserJpaEntity user = createUser();
    UserJpaEntity anotherUser = createUser();
    ChatJpaEntity chat = createPrivateChat(user, anotherUser);

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), anotherUser.getId(), BASE_TIME);
    insertTextMessage(SECOND_MESSAGE_ID, chat.getId(), anotherUser.getId(), BASE_TIME);
    insertTextMessage(
        THIRD_MESSAGE_ID, chat.getId(), anotherUser.getId(), BASE_TIME.plusSeconds(1));

    updateLastReadMessage(chat.getId(), user.getId(), SECOND_MESSAGE_ID);

    List<UnreadCountProjection> projections =
        messageRepository.findUnreadCounts(user.getId(), List.of(chat.getId()));

    assertThat(projections)
        .singleElement()
        .satisfies(
            projection -> {
              assertThat(projection.getChatId()).isEqualTo(chat.getId());
              assertThat(projection.getUnreadCount()).isEqualTo(1);
            });
  }

  @Test
  void shouldNotCountOwnMessagesAsUnread() {
    UserJpaEntity user = createUser();
    ChatJpaEntity chat = createPrivateChat(user, createUser());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), user.getId(), BASE_TIME);

    List<UnreadCountProjection> projections =
        messageRepository.findUnreadCounts(user.getId(), List.of(chat.getId()));

    assertThat(projections)
        .singleElement()
        .satisfies(
            projection -> {
              assertThat(projection.getChatId()).isEqualTo(chat.getId());
              assertThat(projection.getUnreadCount()).isZero();
            });
  }

  @Test
  void shouldReturnNoneStatusWhenLastMessageWasSentByAnotherUser() {
    UserJpaEntity user = createUser();
    UserJpaEntity anotherUser = createUser();
    ChatJpaEntity chat = createPrivateChat(user, anotherUser);

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), anotherUser.getId(), BASE_TIME);

    List<LastMessageStatusProjection> projections =
        messageRepository.findLastMessageStatuses(user.getId(), List.of(chat.getId()));

    assertThat(projections).hasSize(1);
    assertThat(projections.getFirst().getStatus()).isEqualTo("NONE");
  }

  @Test
  void shouldReturnSentStatusWhenLastMessageWasNotRead() {
    UserJpaEntity user = createUser();
    UserJpaEntity anotherUser = createUser();
    ChatJpaEntity chat = createPrivateChat(user, anotherUser);

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), user.getId(), BASE_TIME);

    List<LastMessageStatusProjection> projections =
        messageRepository.findLastMessageStatuses(user.getId(), List.of(chat.getId()));

    assertThat(projections).hasSize(1);
    assertThat(projections.getFirst().getStatus()).isEqualTo("SENT");
  }

  @Test
  void shouldReturnReadStatusWhenAnotherUserReadLastMessage() {
    UserJpaEntity user = createUser();
    UserJpaEntity anotherUser = createUser();
    ChatJpaEntity chat = createPrivateChat(user, anotherUser);

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), user.getId(), BASE_TIME);

    updateLastReadMessage(chat.getId(), anotherUser.getId(), FIRST_MESSAGE_ID);

    List<LastMessageStatusProjection> projections =
        messageRepository.findLastMessageStatuses(user.getId(), List.of(chat.getId()));

    assertThat(projections).hasSize(1);
    assertThat(projections.getFirst().getStatus()).isEqualTo("READ");
  }

  @Test
  void shouldCountUnreadMessageWithSameCreatedAtAndGreaterId() {
    UserJpaEntity user = createUser();
    UserJpaEntity anotherUser = createUser();
    ChatJpaEntity chat = createPrivateChat(user, anotherUser);

    UUID lastReadMessageId = FIRST_MESSAGE_ID;
    UUID unreadMessageId = SECOND_MESSAGE_ID;

    insertTextMessage(lastReadMessageId, chat.getId(), anotherUser.getId(), BASE_TIME);
    insertTextMessage(unreadMessageId, chat.getId(), anotherUser.getId(), BASE_TIME);

    updateLastReadMessage(chat.getId(), user.getId(), lastReadMessageId);

    List<UnreadCountProjection> projections =
        messageRepository.findUnreadCounts(user.getId(), List.of(chat.getId()));

    assertThat(projections)
        .singleElement()
        .satisfies(
            projection -> {
              assertThat(projection.getChatId()).isEqualTo(chat.getId());
              assertThat(projection.getUnreadCount()).isEqualTo(1);
            });
  }

  @Test
  void shouldNotCountMessageWithSameCreatedAtAndSmallerId() {
    UserJpaEntity user = createUser();
    UserJpaEntity anotherUser = createUser();
    ChatJpaEntity chat = createPrivateChat(user, anotherUser);

    UUID unreadCandidateId = FIRST_MESSAGE_ID;
    UUID lastReadMessageId = SECOND_MESSAGE_ID;

    insertTextMessage(unreadCandidateId, chat.getId(), anotherUser.getId(), BASE_TIME);
    insertTextMessage(lastReadMessageId, chat.getId(), anotherUser.getId(), BASE_TIME);

    updateLastReadMessage(chat.getId(), user.getId(), lastReadMessageId);

    List<UnreadCountProjection> projections =
        messageRepository.findUnreadCounts(user.getId(), List.of(chat.getId()));

    assertThat(projections)
        .singleElement()
        .satisfies(
            projection -> {
              assertThat(projection.getChatId()).isEqualTo(chat.getId());
              assertThat(projection.getUnreadCount()).isZero();
            });
  }

  @Test
  void shouldDeleteMessage() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), sender.getId(), BASE_TIME);

    assertThat(messageRepository.existsById(FIRST_MESSAGE_ID)).isTrue();

    messageRepository.deleteById(FIRST_MESSAGE_ID);
    messageRepository.flush();

    assertThat(messageRepository.existsById(FIRST_MESSAGE_ID)).isFalse();
  }

  @Test
  void shouldDeleteMessageAndItsAttachment() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    UUID attachmentId = insertAttachment();

    insertMessage(
        FIRST_MESSAGE_ID, chat.getId(), sender.getId(), null, BASE_TIME, "FILE", attachmentId);

    messageRepository.deleteById(FIRST_MESSAGE_ID);
    messageRepository.flush();

    assertThat(countRows("messages", FIRST_MESSAGE_ID)).isZero();
    assertThat(countRows("file_attachments", attachmentId)).isZero();
  }

  @Test
  void shouldNotAutomaticallyUpdateChatLastMessageAtWhenLastMessageIsDeleted() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    Instant lastMessageAt = BASE_TIME.plusSeconds(10);

    jdbcTemplate.update(
        "UPDATE chats SET last_message_at = ? WHERE id = ?",
        Timestamp.from(lastMessageAt),
        chat.getId());

    insertTextMessage(FIRST_MESSAGE_ID, chat.getId(), sender.getId(), lastMessageAt);

    messageRepository.deleteById(FIRST_MESSAGE_ID);
    messageRepository.flush();

    Instant actualLastMessageAt =
        jdbcTemplate.queryForObject(
            "SELECT last_message_at FROM chats WHERE id = ?",
            (rs, rowNum) -> rs.getTimestamp("last_message_at").toInstant(),
            chat.getId());

    assertThat(actualLastMessageAt).isEqualTo(lastMessageAt);
  }

  @Test
  void shouldUpdateChatLastMessageAt() {
    UserJpaEntity sender = createUser();
    ChatJpaEntity chat = createPrivateChat(sender, createUser());

    Instant updatedAt = BASE_TIME.plusSeconds(30);

    chat.update(null, updatedAt);

    entityManager.flush();
    entityManager.clear();

    Instant actual =
        jdbcTemplate.queryForObject(
            "SELECT last_message_at FROM chats WHERE id = ?",
            (rs, rowNum) -> rs.getTimestamp("last_message_at").toInstant(),
            chat.getId());

    assertThat(actual).isEqualTo(updatedAt);
  }

  private UserJpaEntity createUser() {
    UUID id = UUID.randomUUID();

    jdbcTemplate.update(
        """
        INSERT INTO users (
            id, handle, username, email, password_hash, role, created_at
        )
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """,
        id,
        randomHandle(),
        "username-" + id,
        id + "@example.com",
        "password-hash",
        "USER",
        Timestamp.from(BASE_TIME));

    return entityManager.find(UserJpaEntity.class, id);
  }

  private ChatJpaEntity createPrivateChat(UserJpaEntity firstUser, UserJpaEntity secondUser) {

    UUID id = UUID.randomUUID();

    UUID firstId = firstUser.getId();
    UUID secondId = secondUser.getId();

    String privateKey =
        firstId.compareTo(secondId) < 0 ? firstId + "_" + secondId : secondId + "_" + firstId;

    jdbcTemplate.update(
        """
        INSERT INTO chats (id, name, type, created_at, private_key)
        VALUES (?, NULL, 'PRIVATE', ?, ?)
        """,
        id,
        Timestamp.from(BASE_TIME),
        privateKey);

    insertChatMember(id, firstId, null, "ADMIN");
    insertChatMember(id, secondId, null, "MEMBER");

    return entityManager.find(ChatJpaEntity.class, id);
  }

  private ChatJpaEntity createGroupChat(
      UserJpaEntity admin, UserJpaEntity firstMember, UserJpaEntity secondMember) {

    UUID id = UUID.randomUUID();

    jdbcTemplate.update(
        """
        INSERT INTO chats (id, name, type, created_at)
        VALUES (?, ?, 'GROUP', ?)
        """,
        id,
        "Group " + id,
        Timestamp.from(BASE_TIME));

    insertChatMember(id, admin.getId(), null, "ADMIN");
    insertChatMember(id, firstMember.getId(), null, "MEMBER");
    insertChatMember(id, secondMember.getId(), null, "MEMBER");

    return entityManager.find(ChatJpaEntity.class, id);
  }

  private void insertChatMember(UUID chatId, UUID userId, UUID lastReadMessageId, String role) {

    jdbcTemplate.update(
        """
        INSERT INTO chat_members (id, chat_id, user_id, role, joined_at, last_read_message_id)
        VALUES (?, ?, ?, ?, ?, ?)
        """,
        UUID.randomUUID(),
        chatId,
        userId,
        role,
        Timestamp.from(BASE_TIME),
        lastReadMessageId);
  }

  private void updateLastReadMessage(UUID chatId, UUID userId, UUID messageId) {

    jdbcTemplate.update(
        """
        UPDATE chat_members
        SET last_read_message_id = ?
        WHERE chat_id = ? AND user_id = ?
        """,
        messageId,
        chatId,
        userId);
  }

  private void insertTextMessage(UUID id, UUID chatId, UUID senderId, Instant createdAt) {

    insertMessage(id, chatId, senderId, "encrypted", createdAt, "TEXT", null);
  }

  private void insertMessage(
      UUID id,
      UUID chatId,
      UUID senderId,
      String encryptedContent,
      Instant createdAt,
      String type,
      UUID attachmentId) {

    jdbcTemplate.update(
        """
        INSERT INTO messages (
            id, chat_id, sender_id, encrypted_content,
            created_at, type, file_attachment_id
        )
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """,
        id,
        chatId,
        senderId,
        encryptedContent,
        Timestamp.from(createdAt),
        type,
        attachmentId);
  }

  private UUID insertAttachment() {
    return insertAttachment("application/pdf");
  }

  private UUID insertAttachment(String contentType) {
    UUID id = UUID.randomUUID();

    jdbcTemplate.update(
        """
        INSERT INTO file_attachments (
            id, original_file_name, storage_file_name,
            content_type, size, created_at
        )
        VALUES (?, ?, ?, ?, ?, ?)
        """,
        id,
        "file.pdf",
        UUID.randomUUID() + ".enc",
        contentType,
        1024L,
        Timestamp.from(BASE_TIME));

    return id;
  }

  private long countRows(String table, UUID id) {
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM " + table + " WHERE id = ?", Long.class, id);
  }

  private String randomHandle() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 7);
  }
}
