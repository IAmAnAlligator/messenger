package com.jeannimi.messenger.application.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.application.chat.command.ChatCreateCommand;
import com.jeannimi.messenger.application.chat.command.RenameChatCommand;
import com.jeannimi.messenger.application.chat.dto.ChatMemberResult;
import com.jeannimi.messenger.application.chat.dto.ChatResult;
import com.jeannimi.messenger.application.common.pagination.Cursor;
import com.jeannimi.messenger.application.common.pagination.CursorPageQuery;
import com.jeannimi.messenger.application.common.pagination.CursorPageResult;
import com.jeannimi.messenger.application.exception.ForbiddenException;
import com.jeannimi.messenger.application.exception.NotFoundException;
import com.jeannimi.messenger.application.user.dto.UserProfileResult;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.exception.ChatException;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=false",
      "spring.kafka.listener.auto-startup=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
// @DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ChatServiceImplIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(ChatServiceImplIT.class);

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_chat_service_it");

    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  private static final Instant BASE_TIME =
      Instant.parse("2026-01-01T10:00:00Z").truncatedTo(ChronoUnit.MICROS);

  @Autowired private ChatServiceImpl chatService;

  private UUID firstUserId;
  private UUID secondUserId;
  private UUID thirdUserId;
  private UUID chatId;

  @BeforeEach
  void setUp() {

    cleanDatabase();

    firstUserId = insertUser();
    secondUserId = insertUser();
    thirdUserId = insertUser();

    chatId = insertGroupChat("Test group");

    insertChatMember(chatId, firstUserId, "ADMIN", null);
    insertChatMember(chatId, secondUserId, "MEMBER", null);
    insertChatMember(chatId, thirdUserId, "MEMBER", null);
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(ChatServiceImplIT.class);
  }

  // -------------------------------------------------------------------------
  // findPrivateChat
  // -------------------------------------------------------------------------

  @Test
  void findPrivateChat_shouldReturnChat_whenPrivateChatExists() {
    UUID privateChatId = insertPrivateChat(firstUserId, secondUserId);

    var result = chatService.findPrivateChat(new UserId(firstUserId), new UserId(secondUserId));

    assertThat(result).isPresent();
    assertThat(result.get().id().value()).isEqualTo(privateChatId);
    assertThat(result.get().type()).isEqualTo("PRIVATE");
    assertThat(result.get().members()).hasSize(2);
  }

  @Test
  void findPrivateChat_shouldReturnEmpty_whenPrivateChatDoesNotExist() {
    var result = chatService.findPrivateChat(new UserId(firstUserId), new UserId(secondUserId));

    assertThat(result).isEmpty();
  }

  @Test
  void findPrivateChat_shouldReturnSameChatRegardlessOfUserOrder() {
    UUID privateChatId = insertPrivateChat(firstUserId, secondUserId);

    var firstResult =
        chatService.findPrivateChat(new UserId(firstUserId), new UserId(secondUserId));

    var secondResult =
        chatService.findPrivateChat(new UserId(secondUserId), new UserId(firstUserId));

    assertThat(firstResult).isPresent();
    assertThat(secondResult).isPresent();
    assertThat(firstResult.get().id().value()).isEqualTo(privateChatId);
    assertThat(secondResult.get().id().value()).isEqualTo(privateChatId);
  }

  // -------------------------------------------------------------------------
  // getMemberProfile
  // -------------------------------------------------------------------------

  @Test
  void getMemberProfile_shouldReturnProfile_whenCurrentUserAndTargetAreMembers() {
    UserProfileResult result =
        chatService.getMemberProfile(
            new ChatId(chatId), new UserId(firstUserId), new UserId(secondUserId));

    assertThat(result).isNotNull();
    assertThat(result.id().value()).isEqualTo(secondUserId);
  }

  @Test
  void getMemberProfile_shouldThrowForbiddenException_whenCurrentUserIsNotMember() {
    UUID outsiderId = insertUser();

    assertThatThrownBy(
            () ->
                chatService.getMemberProfile(
                    new ChatId(chatId), new UserId(outsiderId), new UserId(firstUserId)))
        .isInstanceOf(ForbiddenException.class);
  }

  @Test
  void getMemberProfile_shouldThrowNotFoundException_whenTargetIsNotMember() {
    UUID outsiderId = insertUser();

    assertThatThrownBy(
            () ->
                chatService.getMemberProfile(
                    new ChatId(chatId), new UserId(firstUserId), new UserId(outsiderId)))
        .isInstanceOf(NotFoundException.class);
  }

  // -------------------------------------------------------------------------
  // createGroupChat
  // -------------------------------------------------------------------------

  @Test
  void createGroupChat_shouldThrowChatException_whenNoMembersProvided() {
    ChatCreateCommand command = new ChatCreateCommand("Empty group", List.of());

    int chatsBefore = countChats("GROUP");

    assertThatThrownBy(() -> chatService.createGroupChat(command, new UserId(firstUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(countChats("GROUP")).isEqualTo(chatsBefore);
  }

  @Test
  void createGroupChat_shouldCreateGroupAndPublishEvent() {
    String groupName = "New integration group";

    ChatCreateCommand command =
        new ChatCreateCommand(
            groupName, List.of(new UserId(secondUserId), new UserId(thirdUserId)));

    ChatResult result = chatService.createGroupChat(command, new UserId(firstUserId));

    assertThat(result).isNotNull();
    assertThat(result.type()).isEqualTo("GROUP");
    assertThat(result.name()).isEqualTo(groupName);
    assertThat(result.members()).hasSize(3);

    UUID createdChatId = result.id().value();

    assertThat(countChatMembers(createdChatId)).isEqualTo(3);
    assertThat(findMemberRole(createdChatId, firstUserId)).isEqualTo("ADMIN");
    assertThat(findMemberRole(createdChatId, secondUserId)).isEqualTo("MEMBER");
    assertThat(findMemberRole(createdChatId, thirdUserId)).isEqualTo("MEMBER");
    assertThat(countOutboxEvents(createdChatId, "CHAT_CREATED")).isEqualTo(1);
  }

  @Test
  void createGroupChat_shouldIgnoreDuplicateMembers() {
    ChatCreateCommand command =
        new ChatCreateCommand(
            "Duplicate members",
            List.of(
                new UserId(firstUserId),
                new UserId(secondUserId),
                new UserId(secondUserId),
                new UserId(thirdUserId)));

    ChatResult result = chatService.createGroupChat(command, new UserId(firstUserId));

    assertThat(result.members()).hasSize(3);
    assertThat(countChatMembers(result.id().value())).isEqualTo(3);
  }

  @Test
  void createGroupChat_shouldNotDuplicateCreator_whenCreatorIsInMemberList() {

    ChatCreateCommand command =
        new ChatCreateCommand(
            "Creator included",
            List.of(new UserId(firstUserId), new UserId(secondUserId), new UserId(thirdUserId)));

    ChatResult result = chatService.createGroupChat(command, new UserId(firstUserId));

    assertThat(result.members()).hasSize(3);
    assertThat(countChatMembers(result.id().value())).isEqualTo(3);

    assertThat(findMemberRole(result.id().value(), firstUserId)).isEqualTo("ADMIN");
  }

  @Test
  void createGroupChat_shouldThrowNotFoundException_whenGroupContainsMissingUser() {
    UUID missingUserId = UUID.randomUUID();

    ChatCreateCommand command =
        new ChatCreateCommand(
            "Invalid group", List.of(new UserId(secondUserId), new UserId(missingUserId)));

    int chatsBefore = countChats("GROUP");

    assertThatThrownBy(() -> chatService.createGroupChat(command, new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);

    assertThat(countChats("GROUP")).isEqualTo(chatsBefore);
  }

  @Test
  void createGroupChat_shouldThrowNotFoundException_whenCreatorDoesNotExist() {
    UUID missingUserId = UUID.randomUUID();

    ChatCreateCommand command =
        new ChatCreateCommand("Invalid creator", List.of(new UserId(secondUserId)));

    int chatsBefore = countChats("GROUP");

    assertThatThrownBy(() -> chatService.createGroupChat(command, new UserId(missingUserId)))
        .isInstanceOf(NotFoundException.class);

    assertThat(countChats("GROUP")).isEqualTo(chatsBefore);
  }

  @Test
  void createGroupChat_shouldCreateGroup_whenMaximumNumberOfMembersIsReached() {
    List<UserId> members = new ArrayList<>();

    // 99 дополнительных участников + создатель = 100.
    for (int i = 0; i < 99; i++) {
      members.add(new UserId(insertUser()));
    }

    ChatCreateCommand command = new ChatCreateCommand("Maximum size group", members);

    int chatsBefore = countChats("GROUP");

    ChatResult result = chatService.createGroupChat(command, new UserId(firstUserId));

    assertThat(result).isNotNull();
    assertThat(result.members()).hasSize(100);
    assertThat(countChatMembers(result.id().value())).isEqualTo(100);
    assertThat(countChats("GROUP")).isEqualTo(chatsBefore + 1);
  }

  @Test
  void createGroupChat_shouldThrowChatException_whenGroupExceedsMaximumNumberOfMembers() {
    List<UserId> members = new ArrayList<>();

    // 100 дополнительных участников + создатель = 101.
    for (int i = 0; i < 100; i++) {
      members.add(new UserId(insertUser()));
    }

    ChatCreateCommand command = new ChatCreateCommand("Too large group", members);

    int chatsBefore = countChats("GROUP");

    assertThatThrownBy(() -> chatService.createGroupChat(command, new UserId(firstUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(countChats("GROUP")).isEqualTo(chatsBefore);
  }

  @Test
  void getOrCreatePrivateChat_shouldCreateChatAndPublishEvent_whenChatDoesNotExist() {
    int chatsBefore = countChats("PRIVATE");

    ChatResult result =
        chatService.getOrCreatePrivateChat(new UserId(firstUserId), new UserId(secondUserId));

    assertThat(result).isNotNull();
    assertThat(result.type()).isEqualTo("PRIVATE");
    assertThat(result.members()).hasSize(2);

    UUID createdChatId = result.id().value();

    assertThat(countChats("PRIVATE")).isEqualTo(chatsBefore + 1);
    assertThat(countChatMembers(createdChatId)).isEqualTo(2);
    assertThat(countOutboxEvents(createdChatId, "CHAT_CREATED")).isEqualTo(1);
  }

  @Test
  void getOrCreatePrivateChat_shouldReturnExistingChat_whenChatAlreadyExists() {
    UUID existingChatId = insertPrivateChat(firstUserId, secondUserId);
    int chatsBefore = countChats("PRIVATE");

    ChatResult result =
        chatService.getOrCreatePrivateChat(new UserId(firstUserId), new UserId(secondUserId));

    assertThat(result.id().value()).isEqualTo(existingChatId);
    assertThat(countChats("PRIVATE")).isEqualTo(chatsBefore);
    assertThat(countOutboxEvents(existingChatId, "CHAT_CREATED")).isZero();
  }

  @Test
  void getOrCreatePrivateChat_shouldReturnSameChat_whenCalledInReverseOrder() {
    int chatsBefore = countChats("PRIVATE");

    ChatResult firstResult =
        chatService.getOrCreatePrivateChat(new UserId(firstUserId), new UserId(secondUserId));

    ChatResult secondResult =
        chatService.getOrCreatePrivateChat(new UserId(secondUserId), new UserId(firstUserId));

    assertThat(secondResult.id()).isEqualTo(firstResult.id());
    assertThat(countChats("PRIVATE")).isEqualTo(chatsBefore + 1);
    assertThat(countOutboxEvents(firstResult.id().value(), "CHAT_CREATED")).isEqualTo(1);
  }

  @Test
  void getOrCreatePrivateChat_shouldThrowNotFoundException_whenOtherUserDoesNotExist() {
    UUID missingUserId = UUID.randomUUID();
    int chatsBefore = countChats("PRIVATE");

    assertThatThrownBy(
            () ->
                chatService.getOrCreatePrivateChat(
                    new UserId(firstUserId), new UserId(missingUserId)))
        .isInstanceOf(NotFoundException.class);

    assertThat(countChats("PRIVATE")).isEqualTo(chatsBefore);
  }

  // -------------------------------------------------------------------------
  // getUserChats
  // -------------------------------------------------------------------------

  @Test
  void getUserChats_shouldReturnChats_whenUserHasChats() {
    var query = new CursorPageQuery<ChatId>(null, null, 10);

    CursorPageResult<ChatResult, ChatId> result =
        chatService.getUserChats(new UserId(firstUserId), query);

    assertThat(result).isNotNull();
    assertThat(result.content()).hasSize(1);
    assertThat(result.content().get(0).id().value()).isEqualTo(chatId);
    assertThat(result.hasNext()).isFalse();
    assertThat(result.nextCursor()).isNull();
  }

  @Test
  void getUserChats_shouldReturnEmptyPage_whenUserHasNoChats() {
    UUID outsiderId = insertUser();

    var query = new CursorPageQuery<ChatId>(null, null, 10);

    CursorPageResult<ChatResult, ChatId> result =
        chatService.getUserChats(new UserId(outsiderId), query);

    assertThat(result.content()).isEmpty();
    assertThat(result.hasNext()).isFalse();
    assertThat(result.nextCursor()).isNull();
  }

  @Test
  void getUserChats_shouldReturnFirstPageAndNextCursor_whenMoreChatsExist() {
    insertGroupChatWithMembers("Second group", firstUserId, secondUserId);
    insertGroupChatWithMembers("Third group", firstUserId, thirdUserId);

    var query = new CursorPageQuery<ChatId>(null, null, 2);

    CursorPageResult<ChatResult, ChatId> result =
        chatService.getUserChats(new UserId(firstUserId), query);

    assertThat(result.content()).hasSize(2);
    assertThat(result.hasNext()).isTrue();
    assertThat(result.nextCursor()).isNotNull();
  }

  @Test
  void getUserChats_shouldReturnNextPage_whenCursorIsProvided() {
    insertGroupChatWithMembers("Second group", firstUserId, secondUserId);
    insertGroupChatWithMembers("Third group", firstUserId, thirdUserId);

    var firstPage =
        chatService.getUserChats(
            new UserId(firstUserId), new CursorPageQuery<ChatId>(null, null, 2));

    Cursor<ChatId> cursor = firstPage.nextCursor();

    var secondPage =
        chatService.getUserChats(
            new UserId(firstUserId), new CursorPageQuery<>(cursor.id(), cursor.time(), 2));

    assertThat(secondPage.content()).hasSize(1);
    assertThat(secondPage.hasNext()).isFalse();
    assertThat(secondPage.nextCursor()).isNull();
  }

  @Test
  void getUserChats_shouldReturnAllChatsWithoutDuplicates_whenFetchingMultiplePages() {
    UUID secondChatId = insertGroupChatWithMembers("Second group", firstUserId, secondUserId);

    UUID thirdChatId = insertGroupChatWithMembers("Third group", firstUserId, thirdUserId);

    UUID fourthChatId = insertGroupChatWithMembers("Fourth group", firstUserId, secondUserId);

    int pageSize = 2;

    var firstPage =
        chatService.getUserChats(
            new UserId(firstUserId), new CursorPageQuery<ChatId>(null, null, pageSize));

    assertThat(firstPage.content()).hasSize(2);
    assertThat(firstPage.hasNext()).isTrue();

    Cursor<ChatId> cursor = firstPage.nextCursor();

    var secondPage =
        chatService.getUserChats(
            new UserId(firstUserId), new CursorPageQuery<>(cursor.id(), cursor.time(), pageSize));

    assertThat(secondPage.hasNext()).isFalse();

    List<UUID> actualIds =
        Stream.of(firstPage, secondPage)
            .flatMap(page -> page.content().stream())
            .map(ChatResult::id)
            .map(ChatId::value)
            .toList();

    assertThat(actualIds)
        .hasSize(4)
        .doesNotHaveDuplicates()
        .containsExactlyInAnyOrder(chatId, secondChatId, thirdChatId, fourthChatId);
  }

  @Test
  void getUserChats_shouldReturnChatsInDescendingOrder_whenChatsHaveDifferentCreatedAt() {
    UUID olderChatId = chatId;

    UUID newerChatId =
        insertGroupChatWithMembers(
            "Newer group", firstUserId, secondUserId, BASE_TIME.plusSeconds(10));

    UUID newestChatId =
        insertGroupChatWithMembers(
            "Newest group", firstUserId, thirdUserId, BASE_TIME.plusSeconds(20));

    CursorPageResult<ChatResult, ChatId> result =
        chatService.getUserChats(new UserId(firstUserId), new CursorPageQuery<>(null, null, 10));

    assertThat(result.content())
        .extracting(chat -> chat.id().value())
        .containsExactly(newestChatId, newerChatId, olderChatId);
  }

  // -------------------------------------------------------------------------
  // getChat
  // -------------------------------------------------------------------------

  @Test
  void getChat_shouldReturnChat_whenUserIsMember() {
    ChatResult result = chatService.getChat(new ChatId(chatId), new UserId(firstUserId));

    assertThat(result).isNotNull();
    assertThat(result.id().value()).isEqualTo(chatId);
    assertThat(result.type()).isEqualTo("GROUP");
    assertThat(result.members()).hasSize(3);
  }

  @Test
  void getChat_shouldThrowForbiddenException_whenUserIsNotMember() {
    UUID outsiderId = insertUser();

    assertThatThrownBy(() -> chatService.getChat(new ChatId(chatId), new UserId(outsiderId)))
        .isInstanceOf(ForbiddenException.class);
  }

  @Test
  void getChat_shouldThrowNotFoundException_whenChatDoesNotExist() {
    UUID missingChatId = UUID.randomUUID();

    assertThatThrownBy(
            () -> chatService.getChat(new ChatId(missingChatId), new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  // -------------------------------------------------------------------------
  // addMember
  // -------------------------------------------------------------------------

  @Test
  void addMember_shouldAddMemberAndPublishEvent() {
    UUID newUserId = insertUser();

    chatService.addMember(new ChatId(chatId), new UserId(newUserId), new UserId(firstUserId));

    assertThat(isChatMember(chatId, newUserId)).isTrue();
    assertThat(findMemberRole(chatId, newUserId)).isEqualTo("MEMBER");
    assertThat(countChatMembers(chatId)).isEqualTo(4);
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_ADDED")).isEqualTo(1);
  }

  @Test
  void addMember_shouldThrowChatException_whenCurrentUserIsNotAdmin() {
    UUID newUserId = insertUser();

    assertThatThrownBy(
            () ->
                chatService.addMember(
                    new ChatId(chatId), new UserId(newUserId), new UserId(secondUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(isChatMember(chatId, newUserId)).isFalse();
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_ADDED")).isZero();
  }

  @Test
  void addMember_shouldThrowNotFoundException_whenUserDoesNotExist() {
    UUID missingUserId = UUID.randomUUID();

    assertThatThrownBy(
            () ->
                chatService.addMember(
                    new ChatId(chatId), new UserId(missingUserId), new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);

    assertThat(countChatMembers(chatId)).isEqualTo(3);
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_ADDED")).isZero();
  }

  @Test
  void addMember_shouldThrowNotFoundException_whenChatDoesNotExist() {
    UUID missingChatId = UUID.randomUUID();
    UUID newUserId = insertUser();

    assertThatThrownBy(
            () ->
                chatService.addMember(
                    new ChatId(missingChatId), new UserId(newUserId), new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void addMember_shouldThrowChatException_whenUserIsAlreadyMember() {
    assertThatThrownBy(
            () ->
                chatService.addMember(
                    new ChatId(chatId), new UserId(secondUserId), new UserId(firstUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(countChatMembers(chatId)).isEqualTo(3);
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_ADDED")).isZero();
  }

  @Test
  void addMember_shouldThrowChatException_whenGroupHasMaximumNumberOfMembers() {
    UUID fullChatId = insertGroupChat("Full group");

    insertChatMember(fullChatId, firstUserId, "ADMIN", null);

    for (int i = 0; i < 99; i++) {
      insertChatMember(fullChatId, insertUser(), "MEMBER", null);
    }

    UUID newUserId = insertUser();

    assertThat(countChatMembers(fullChatId)).isEqualTo(100);

    assertThatThrownBy(
            () ->
                chatService.addMember(
                    new ChatId(fullChatId), new UserId(newUserId), new UserId(firstUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(countChatMembers(fullChatId)).isEqualTo(100);
    assertThat(isChatMember(fullChatId, newUserId)).isFalse();
    assertThat(countOutboxEvents(fullChatId, "CHAT_MEMBER_ADDED")).isZero();
  }

  // -------------------------------------------------------------------------
  // removeMember
  // -------------------------------------------------------------------------

  @Test
  void removeMember_shouldRemoveMemberAndPublishEvent() {
    chatService.removeMember(new ChatId(chatId), new UserId(secondUserId), new UserId(firstUserId));

    assertThat(isChatMember(chatId, secondUserId)).isFalse();
    assertThat(countChatMembers(chatId)).isEqualTo(2);
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_REMOVED")).isEqualTo(1);
  }

  @Test
  void removeMember_shouldThrowChatException_whenCurrentUserIsNotAdmin() {
    assertThatThrownBy(
            () ->
                chatService.removeMember(
                    new ChatId(chatId), new UserId(thirdUserId), new UserId(secondUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(isChatMember(chatId, thirdUserId)).isTrue();
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_REMOVED")).isZero();
  }

  @Test
  void removeMember_shouldThrowChatException_whenTargetIsNotMember() {
    UUID outsiderId = insertUser();

    assertThatThrownBy(
            () ->
                chatService.removeMember(
                    new ChatId(chatId), new UserId(outsiderId), new UserId(firstUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(countChatMembers(chatId)).isEqualTo(3);
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_REMOVED")).isZero();
  }

  @Test
  void removeMember_shouldThrowNotFoundException_whenChatDoesNotExist() {
    UUID missingChatId = UUID.randomUUID();

    assertThatThrownBy(
            () ->
                chatService.removeMember(
                    new ChatId(missingChatId), new UserId(secondUserId), new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  // -------------------------------------------------------------------------
  // deleteChat
  // -------------------------------------------------------------------------

  @Test
  void deleteChat_shouldDeleteChatAndMessagesAndPublishEvent() {
    insertTestMessage(chatId, firstUserId);

    chatService.deleteChat(new ChatId(chatId), new UserId(firstUserId));

    assertThat(chatExists(chatId)).isFalse();
    assertThat(countMessages(chatId)).isZero();
    assertThat(countOutboxEvents(chatId, "CHAT_DELETED")).isEqualTo(1);
  }

  @Test
  void deleteChat_shouldDeleteChatMembers_whenChatIsDeleted() {
    assertThat(countChatMembers(chatId)).isEqualTo(3);

    chatService.deleteChat(new ChatId(chatId), new UserId(firstUserId));

    assertThat(chatExists(chatId)).isFalse();
    assertThat(countChatMembers(chatId)).isZero();
  }

  @Test
  void deleteChat_shouldThrowChatException_whenCurrentUserIsNotAdmin() {
    insertTestMessage(chatId, firstUserId);

    assertThatThrownBy(() -> chatService.deleteChat(new ChatId(chatId), new UserId(secondUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(chatExists(chatId)).isTrue();
    assertThat(countMessages(chatId)).isEqualTo(1);
    assertThat(countOutboxEvents(chatId, "CHAT_DELETED")).isZero();
  }

  @Test
  void deleteChat_shouldThrowNotFoundException_whenChatDoesNotExist() {
    UUID missingChatId = UUID.randomUUID();

    assertThatThrownBy(
            () -> chatService.deleteChat(new ChatId(missingChatId), new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  // -------------------------------------------------------------------------
  // leaveChat
  // -------------------------------------------------------------------------

  @Test
  void leaveChat_shouldRemoveCurrentUserAndPublishEvent() {
    chatService.leaveChat(new ChatId(chatId), new UserId(secondUserId));

    assertThat(isChatMember(chatId, secondUserId)).isFalse();
    assertThat(countChatMembers(chatId)).isEqualTo(2);
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_LEFT")).isEqualTo(1);
  }

  @Test
  void leaveChat_shouldThrowChatException_whenUserIsNotMember() {
    UUID outsiderId = insertUser();

    assertThatThrownBy(() -> chatService.leaveChat(new ChatId(chatId), new UserId(outsiderId)))
        .isInstanceOf(ChatException.class);

    assertThat(countChatMembers(chatId)).isEqualTo(3);
    assertThat(countOutboxEvents(chatId, "CHAT_MEMBER_LEFT")).isZero();
  }

  @Test
  void leaveChat_shouldThrowNotFoundException_whenChatDoesNotExist() {
    UUID missingChatId = UUID.randomUUID();

    assertThatThrownBy(
            () -> chatService.leaveChat(new ChatId(missingChatId), new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  // -------------------------------------------------------------------------
  // getMembers
  // -------------------------------------------------------------------------

  @Test
  void getMembers_shouldReturnAllMembers_whenUserIsMember() {
    List<ChatMemberResult> result =
        chatService.getMembers(new ChatId(chatId), new UserId(firstUserId));

    assertThat(result).hasSize(3);
    assertThat(result)
        .extracting(member -> member.user().id().value())
        .containsExactlyInAnyOrder(firstUserId, secondUserId, thirdUserId);
  }

  @Test
  void getMembers_shouldThrowForbiddenException_whenUserIsNotMember() {
    UUID outsiderId = insertUser();

    assertThatThrownBy(() -> chatService.getMembers(new ChatId(chatId), new UserId(outsiderId)))
        .isInstanceOf(ForbiddenException.class);
  }

  @Test
  void getMembers_shouldThrowNotFoundException_whenChatDoesNotExist() {
    UUID missingChatId = UUID.randomUUID();

    assertThatThrownBy(
            () -> chatService.getMembers(new ChatId(missingChatId), new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  // -------------------------------------------------------------------------
  // renameChat
  // -------------------------------------------------------------------------

  @Test
  void renameChat_shouldUpdateNameAndPublishEvent() {
    String newName = "Renamed integration group";

    chatService.renameChat(
        new ChatId(chatId), new RenameChatCommand(newName), new UserId(firstUserId));

    assertThat(findChatName(chatId)).isEqualTo(newName);
    assertThat(countOutboxEvents(chatId, "CHAT_RENAMED")).isEqualTo(1);
  }

  @Test
  void renameChat_shouldThrowChatException_whenCurrentUserIsNotAdmin() {
    String oldName = findChatName(chatId);

    assertThatThrownBy(
            () ->
                chatService.renameChat(
                    new ChatId(chatId),
                    new RenameChatCommand("Unauthorized rename"),
                    new UserId(secondUserId)))
        .isInstanceOf(ChatException.class);

    assertThat(findChatName(chatId)).isEqualTo(oldName);
    assertThat(countOutboxEvents(chatId, "CHAT_RENAMED")).isZero();
  }

  @Test
  void renameChat_shouldThrowNotFoundException_whenChatDoesNotExist() {
    UUID missingChatId = UUID.randomUUID();

    assertThatThrownBy(
            () ->
                chatService.renameChat(
                    new ChatId(missingChatId),
                    new RenameChatCommand("New name"),
                    new UserId(firstUserId)))
        .isInstanceOf(NotFoundException.class);
  }

  // -------------------------------------------------------------------------
  // isParticipant
  // -------------------------------------------------------------------------

  @Test
  void isParticipant_shouldReturnTrue_whenUserIsMember() {
    boolean result = chatService.isParticipant(new ChatId(chatId), new UserId(firstUserId));

    assertThat(result).isTrue();
  }

  @Test
  void isParticipant_shouldReturnFalse_whenUserIsNotMember() {
    UUID outsiderId = insertUser();

    boolean result = chatService.isParticipant(new ChatId(chatId), new UserId(outsiderId));

    assertThat(result).isFalse();
  }

  @Test
  void isParticipant_shouldReturnFalse_whenChatDoesNotExist() {
    UUID missingChatId = UUID.randomUUID();

    boolean result = chatService.isParticipant(new ChatId(missingChatId), new UserId(firstUserId));

    assertThat(result).isFalse();
  }

  // -------------------------------------------------------------------------
  // Test data helpers
  // -------------------------------------------------------------------------

  private UUID insertUser() {
    UUID id = UUID.randomUUID();

    String handle = UUID.randomUUID().toString().replace("-", "").substring(0, 7);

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
        VALUES (?, ?, ?, ?, ?, 'USER', ?)
        """,
        id,
        handle,
        "test-user",
        id + "@test.local",
        "test-password-hash",
        Timestamp.from(BASE_TIME));

    return id;
  }

  private UUID insertGroupChat(String name) {
    return insertGroupChat(name, BASE_TIME);
  }

  private UUID insertGroupChat(String name, Instant createdAt) {
    UUID id = UUID.randomUUID();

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
        VALUES (?, ?, 'GROUP', ?, NULL, NULL, 0)
        """,
        id,
        name,
        Timestamp.from(createdAt));

    return id;
  }

  private UUID insertGroupChatWithMembers(String name, UUID adminId, UUID memberId) {
    return insertGroupChatWithMembers(name, adminId, memberId, BASE_TIME);
  }

  private UUID insertGroupChatWithMembers(
      String name, UUID adminId, UUID memberId, Instant createdAt) {

    UUID id = insertGroupChat(name, createdAt);

    insertChatMember(id, adminId, "ADMIN", null);
    insertChatMember(id, memberId, "MEMBER", null);

    return id;
  }

  private UUID insertPrivateChat(UUID firstId, UUID secondId) {
    UUID id = UUID.randomUUID();

    String privateKey =
        firstId.compareTo(secondId) < 0 ? firstId + "_" + secondId : secondId + "_" + firstId;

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
        VALUES (?, NULL, 'PRIVATE', ?, NULL, ?, 0)
        """,
        id,
        Timestamp.from(BASE_TIME),
        privateKey);

    insertChatMember(id, firstId, "ADMIN", null);
    insertChatMember(id, secondId, "MEMBER", null);

    return id;
  }

  private void insertChatMember(
      UUID targetChatId, UUID userId, String role, UUID lastReadMessageId) {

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
        VALUES (?, ?, ?, ?, ?, ?)
        """,
        UUID.randomUUID(),
        targetChatId,
        userId,
        role,
        Timestamp.from(BASE_TIME),
        lastReadMessageId);
  }

  private void insertTestMessage(UUID targetChatId, UUID senderId) {
    jdbcTemplate.update(
        """
        INSERT INTO messages (
            id,
            chat_id,
            sender_id,
            encrypted_content,
            created_at,
            type,
            file_attachment_id
        )
        VALUES (?, ?, ?, ?, ?, 'TEXT', NULL)
        """,
        UUID.randomUUID(),
        targetChatId,
        senderId,
        "integration-test-encrypted-content",
        Timestamp.from(BASE_TIME.plusSeconds(1)));
  }

  private int countChats(String type) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM chats
        WHERE type = ?
        """,
        Integer.class,
        type);
  }

  private int countChatMembers(UUID targetChatId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM chat_members
        WHERE chat_id = ?
        """,
        Integer.class,
        targetChatId);
  }

  private int countMessages(UUID targetChatId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM messages
        WHERE chat_id = ?
        """,
        Integer.class,
        targetChatId);
  }

  private int countOutboxEvents(UUID aggregateId, String eventType) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COUNT(*)
        FROM outbox_events
        WHERE aggregate_id::text = ?
          AND event_type = ?
        """,
        Integer.class,
        aggregateId.toString(),
        eventType);
  }

  private boolean isChatMember(UUID targetChatId, UUID userId) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            """
            SELECT EXISTS (
                SELECT 1
                FROM chat_members
                WHERE chat_id = ?
                  AND user_id = ?
            )
            """,
            Boolean.class,
            targetChatId,
            userId));
  }

  private boolean chatExists(UUID targetChatId) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            """
            SELECT EXISTS (
                SELECT 1
                FROM chats
                WHERE id = ?
            )
            """,
            Boolean.class,
            targetChatId));
  }

  private String findMemberRole(UUID targetChatId, UUID userId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT role
        FROM chat_members
        WHERE chat_id = ?
          AND user_id = ?
        """,
        String.class,
        targetChatId,
        userId);
  }

  private String findChatName(UUID targetChatId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT name
        FROM chats
        WHERE id = ?
        """,
        String.class,
        targetChatId);
  }
}
