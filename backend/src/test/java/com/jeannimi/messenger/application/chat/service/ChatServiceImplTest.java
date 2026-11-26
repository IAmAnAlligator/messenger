package com.jeannimi.messenger.application.chat.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.application.chat.ChatApplicationConstants;
import com.jeannimi.messenger.application.chat.command.ChatCreateCommand;
import com.jeannimi.messenger.application.chat.command.RenameChatCommand;
import com.jeannimi.messenger.application.chat.dto.ChatResult;
import com.jeannimi.messenger.application.common.pagination.CursorPageQuery;
import com.jeannimi.messenger.application.event.*;
import com.jeannimi.messenger.application.exception.*;
import com.jeannimi.messenger.application.message.service.MessageService;
import com.jeannimi.messenger.application.port.out.common.IdGenerator;
import com.jeannimi.messenger.application.port.out.messaging.EventPublisherPort;
import com.jeannimi.messenger.application.port.out.repository.*;
import com.jeannimi.messenger.domain.chat.*;
import com.jeannimi.messenger.domain.exception.ChatException;
import com.jeannimi.messenger.domain.outbox.AggregateId;
import com.jeannimi.messenger.domain.user.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class ChatServiceImplTest {

  @Mock private ChatRepositoryPort chatRepository;
  @Mock private UserRepositoryPort userRepository;
  @Mock private MessageRepositoryPort messageRepository;
  @Mock private ChatMemberRepositoryPort chatMemberRepository;
  @Mock private MessageService messageService;
  @Mock private EventPublisherPort eventPublisher;
  @Mock private IdGenerator idGenerator;

  @InjectMocks private ChatServiceImpl chatService;

  private User creator;
  private User secondUser;
  private User thirdUser;

  private UserId creatorId;
  private UserId secondUserId;
  private UserId thirdUserId;

  private ChatId chatId;

  private final AtomicInteger idCounter = new AtomicInteger();

  @BeforeEach
  void setUp() {
    creator = createUser("user001");
    secondUser = createUser("user002");
    thirdUser = createUser("user003");

    creatorId = creator.getId();
    secondUserId = secondUser.getId();
    thirdUserId = thirdUser.getId();

    chatId = new ChatId(uuid("chat001"));
  }

  // =========================================================
  // FIND PRIVATE CHAT
  // =========================================================

  @Test
  void findPrivateChat_shouldReturnChat_whenChatExists() {
    Chat chat = createPrivateChat();

    when(chatRepository.findByPrivateKey(Chat.buildPrivateKey(creatorId, secondUserId)))
        .thenReturn(Optional.of(chat));

    Optional<ChatResult> result = chatService.findPrivateChat(creatorId, secondUserId);

    assertTrue(result.isPresent());
    assertEquals(chatId, result.get().id());
    assertEquals("PRIVATE", result.get().type());

    verify(chatRepository).findByPrivateKey(Chat.buildPrivateKey(creatorId, secondUserId));
    verifyNoMoreInteractions(chatRepository);
  }

  @Test
  void findPrivateChat_shouldReturnEmpty_whenChatDoesNotExist() {
    when(chatRepository.findByPrivateKey(anyString())).thenReturn(Optional.empty());

    Optional<ChatResult> result = chatService.findPrivateChat(creatorId, secondUserId);

    assertTrue(result.isEmpty());

    verify(chatRepository).findByPrivateKey(anyString());
    verifyNoMoreInteractions(chatRepository);
  }

  // =========================================================
  // GET MEMBER PROFILE
  // =========================================================

  @Test
  void getMemberProfile_shouldReturnProfile_whenBothUsersAreMembers() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, creatorId)).thenReturn(true);
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, secondUserId)).thenReturn(true);
    when(userRepository.findById(secondUserId)).thenReturn(Optional.of(secondUser));

    var result = chatService.getMemberProfile(chatId, creatorId, secondUserId);

    assertEquals(secondUserId, result.id());
    assertEquals(secondUser.getUsername().getValue(), result.username());
    assertEquals(secondUser.getHandle().getValue(), result.handle());

    verify(chatMemberRepository).existsByChatIdAndUserId(chatId, creatorId);
    verify(chatMemberRepository).existsByChatIdAndUserId(chatId, secondUserId);
    verify(userRepository).findById(secondUserId);
  }

  @Test
  void getMemberProfile_shouldThrowForbidden_whenCurrentUserIsNotMember() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, creatorId)).thenReturn(false);

    assertThrows(
        ForbiddenException.class,
        () -> chatService.getMemberProfile(chatId, creatorId, secondUserId));

    verify(chatMemberRepository).existsByChatIdAndUserId(chatId, creatorId);

    verify(chatMemberRepository, never()).existsByChatIdAndUserId(chatId, secondUserId);

    verifyNoInteractions(userRepository);
  }

  @Test
  void getMemberProfile_shouldThrowNotFound_whenTargetUserIsNotMember() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, creatorId)).thenReturn(true);
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, secondUserId)).thenReturn(false);

    assertThrows(
        NotFoundException.class,
        () -> chatService.getMemberProfile(chatId, creatorId, secondUserId));

    verifyNoInteractions(userRepository);
  }

  // =========================================================
  // CREATE PRIVATE CHAT
  // =========================================================

  @Test
  void createChat_shouldCreatePrivateChat() {

    stubGeneratedIds();

    ChatCreateCommand command =
        new ChatCreateCommand(null, List.of(secondUserId), ChatType.PRIVATE);

    when(userRepository.findById(creatorId)).thenReturn(Optional.of(creator));
    when(userRepository.findById(secondUserId)).thenReturn(Optional.of(secondUser));
    when(chatRepository.findByPrivateKey(anyString())).thenReturn(Optional.empty());
    when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

    ChatResult result = chatService.createChat(command, creatorId);

    assertEquals("PRIVATE", result.type());
    assertEquals(2, result.members().size());

    verify(chatRepository).save(any(Chat.class));

    verify(eventPublisher)
        .publish(eq(EventType.CHAT_CREATED), any(AggregateId.class), any(ChatCreatedEvent.class));
  }

  @Test
  void createChat_shouldThrowBadRequest_whenPrivateChatHasIncorrectNumberOfMembers() {
    ChatCreateCommand command =
        new ChatCreateCommand(null, List.of(secondUserId, thirdUserId), ChatType.PRIVATE);

    when(userRepository.findById(creatorId)).thenReturn(Optional.of(creator));

    assertThrows(BadRequestException.class, () -> chatService.createChat(command, creatorId));

    verify(chatRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void createChat_shouldThrowConflict_whenPrivateChatAlreadyExists() {
    ChatCreateCommand command =
        new ChatCreateCommand(null, List.of(secondUserId), ChatType.PRIVATE);

    when(userRepository.findById(creatorId)).thenReturn(Optional.of(creator));
    when(userRepository.findById(secondUserId)).thenReturn(Optional.of(secondUser));
    when(chatRepository.findByPrivateKey(anyString())).thenReturn(Optional.of(createPrivateChat()));

    assertThrows(ConflictException.class, () -> chatService.createChat(command, creatorId));

    verify(chatRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void createChat_shouldThrowConflict_whenPrivateChatSaveViolatesUniqueConstraint() {

    stubGeneratedIds();

    ChatCreateCommand command =
        new ChatCreateCommand(null, List.of(secondUserId), ChatType.PRIVATE);

    when(userRepository.findById(creatorId)).thenReturn(Optional.of(creator));
    when(userRepository.findById(secondUserId)).thenReturn(Optional.of(secondUser));
    when(chatRepository.findByPrivateKey(anyString())).thenReturn(Optional.empty());
    when(chatRepository.save(any(Chat.class)))
        .thenThrow(new DataIntegrityViolationException("Duplicate private key"));

    assertThrows(ConflictException.class, () -> chatService.createChat(command, creatorId));

    verify(chatRepository).save(any(Chat.class));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void createChat_shouldThrowNotFound_whenCreatorDoesNotExist() {
    ChatCreateCommand command =
        new ChatCreateCommand(null, List.of(secondUserId), ChatType.PRIVATE);

    when(userRepository.findById(creatorId)).thenReturn(Optional.empty());

    assertThrows(NotFoundException.class, () -> chatService.createChat(command, creatorId));

    verifyNoInteractions(chatRepository);
    verifyNoInteractions(eventPublisher);
  }

  // =========================================================
  // CREATE GROUP CHAT
  // =========================================================

  @Test
  void createChat_shouldCreateGroupChat() {

    stubGeneratedIds();

    ChatCreateCommand command =
        new ChatCreateCommand(
            "Test group", List.of(creatorId, secondUserId, thirdUserId), ChatType.GROUP);

    when(userRepository.findById(creatorId)).thenReturn(Optional.of(creator));
    when(userRepository.findAllById(anySet())).thenReturn(List.of(secondUser, thirdUser));
    when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

    ChatResult result = chatService.createChat(command, creatorId);

    assertEquals("GROUP", result.type());
    assertEquals("Test group", result.name());
    assertEquals(3, result.members().size());

    verify(userRepository).findAllById(argThat(ids -> ids.size() == 2));
    verify(chatRepository).save(any(Chat.class));

    verify(eventPublisher)
        .publish(eq(EventType.CHAT_CREATED), any(AggregateId.class), any(ChatCreatedEvent.class));
  }

  @Test
  void createChat_shouldThrowNotFound_whenGroupContainsUnknownUsers() {
    ChatCreateCommand command =
        new ChatCreateCommand("Test group", List.of(secondUserId, thirdUserId), ChatType.GROUP);

    when(userRepository.findById(creatorId)).thenReturn(Optional.of(creator));
    when(userRepository.findAllById(anySet())).thenReturn(List.of(secondUser));

    assertThrows(NotFoundException.class, () -> chatService.createChat(command, creatorId));

    verify(chatRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // =========================================================
  // GET OR CREATE PRIVATE CHAT
  // =========================================================

  @Test
  void getOrCreatePrivateChat_shouldPublishEvent_whenChatWasCreated() {

    stubGeneratedIds();

    Chat chat = createPrivateChat();

    PrivateChatCreateResult createResult = mock(PrivateChatCreateResult.class);

    when(userRepository.findById(creatorId)).thenReturn(Optional.of(creator));
    when(userRepository.findById(secondUserId)).thenReturn(Optional.of(secondUser));

    when(chatRepository.getOrCreatePrivateChat(any(Chat.class))).thenReturn(createResult);

    when(createResult.created()).thenReturn(true);
    when(createResult.chat()).thenReturn(chat);

    ChatResult result = chatService.getOrCreatePrivateChat(creatorId, secondUserId);

    assertEquals(chatId, result.id());

    verify(chatRepository).getOrCreatePrivateChat(any(Chat.class));

    verify(eventPublisher)
        .publish(eq(EventType.CHAT_CREATED), any(AggregateId.class), any(ChatCreatedEvent.class));
  }

  @Test
  void getOrCreatePrivateChat_shouldNotPublishEvent_whenChatAlreadyExists() {

    stubGeneratedIds();

    Chat chat = createPrivateChat();

    PrivateChatCreateResult createResult = mock(PrivateChatCreateResult.class);

    when(userRepository.findById(creatorId)).thenReturn(Optional.of(creator));
    when(userRepository.findById(secondUserId)).thenReturn(Optional.of(secondUser));

    when(chatRepository.getOrCreatePrivateChat(any(Chat.class))).thenReturn(createResult);

    when(createResult.created()).thenReturn(false);
    when(createResult.chat()).thenReturn(chat);

    ChatResult result = chatService.getOrCreatePrivateChat(creatorId, secondUserId);

    assertEquals(chatId, result.id());

    verifyNoInteractions(eventPublisher);
  }

  // =========================================================
  // GET USER CHATS
  // =========================================================

  @Test
  void getUserChats_shouldReturnEmptyPage_whenUserHasNoChats() {
    CursorPageQuery<ChatId> query = new CursorPageQuery<>(null, null, 10);

    when(chatMemberRepository.findFirstPageIds(creatorId, 11)).thenReturn(List.of());

    var result = chatService.getUserChats(creatorId, query);

    assertTrue(result.content().isEmpty());
    assertNull(result.nextCursor());
    assertFalse(result.hasNext());

    verify(chatMemberRepository).findFirstPageIds(creatorId, 11);
    verifyNoInteractions(chatRepository, messageRepository);
  }

  @Test
  void getUserChats_shouldReturnChatsInRepositoryOrder() {
    CursorPageQuery<ChatId> query = new CursorPageQuery<>(null, null, 10);

    Chat firstChat = createGroupChat("group001", creator, secondUser, thirdUser);
    Chat secondChat = createGroupChat("group002", creator, secondUser, thirdUser);

    ChatId firstId = firstChat.getId();
    ChatId secondId = secondChat.getId();

    when(chatMemberRepository.findFirstPageIds(creatorId, 11))
        .thenReturn(List.of(firstId, secondId));

    // Repository deliberately returns chats in reverse order.
    when(chatRepository.findByIdsWithMembers(List.of(firstId, secondId)))
        .thenReturn(List.of(secondChat, firstChat));

    when(messageRepository.findChatListData(creatorId, List.of(firstId, secondId)))
        .thenReturn(List.of());

    var result = chatService.getUserChats(creatorId, query);

    assertEquals(2, result.content().size());
    assertEquals(firstId, result.content().get(0).id());
    assertEquals(secondId, result.content().get(1).id());

    assertFalse(result.hasNext());
    assertNull(result.nextCursor());
  }

  @Test
  void getUserChats_shouldLimitPageSizeToMaximum() {
    CursorPageQuery<ChatId> query =
        new CursorPageQuery<>(null, null, ChatApplicationConstants.MAX_CHAT_PAGE_SIZE + 100);

    when(chatMemberRepository.findFirstPageIds(
            creatorId, ChatApplicationConstants.MAX_CHAT_PAGE_SIZE + 1))
        .thenReturn(List.of());

    chatService.getUserChats(creatorId, query);

    verify(chatMemberRepository)
        .findFirstPageIds(creatorId, ChatApplicationConstants.MAX_CHAT_PAGE_SIZE + 1);
  }

  // =========================================================
  // GET CHAT
  // =========================================================

  @Test
  void getChat_shouldReturnChat_whenUserIsMember() {
    Chat chat = createPrivateChat();

    when(chatRepository.findByIdWithMembers(chatId)).thenReturn(Optional.of(chat));

    ChatResult result = chatService.getChat(chatId, creatorId);

    assertEquals(chatId, result.id());
    assertEquals("PRIVATE", result.type());
  }

  @Test
  void getChat_shouldThrowForbidden_whenUserIsNotMember() {
    Chat chat = createPrivateChat();

    when(chatRepository.findByIdWithMembers(chatId)).thenReturn(Optional.of(chat));

    assertThrows(ForbiddenException.class, () -> chatService.getChat(chatId, thirdUserId));
  }

  @Test
  void getChat_shouldThrowNotFound_whenChatDoesNotExist() {
    when(chatRepository.findByIdWithMembers(chatId)).thenReturn(Optional.empty());

    assertThrows(NotFoundException.class, () -> chatService.getChat(chatId, creatorId));
  }

  // =========================================================
  // ADD MEMBER
  // =========================================================

  @Test
  void addMember_shouldAddMemberAndPublishEvent() {

    stubGeneratedIds();

    Chat chat = createGroupChat("group003", creator, secondUser, thirdUser);
    User newUser = createUser("user004");

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));
    when(userRepository.findById(newUser.getId())).thenReturn(Optional.of(newUser));
    when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

    chatService.addMember(chat.getId(), newUser.getId(), creatorId);

    assertTrue(chat.hasMember(newUser.getId()));

    verify(chatRepository).save(chat);

    verify(eventPublisher)
        .publish(
            eq(EventType.CHAT_MEMBER_ADDED),
            any(AggregateId.class),
            any(ChatMemberAddedEvent.class));
  }

  @Test
  void addMember_shouldThrowNotFound_whenUserDoesNotExist() {
    Chat chat = createGroupChat("group004", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));
    when(userRepository.findById(thirdUserId)).thenReturn(Optional.empty());

    assertThrows(
        NotFoundException.class, () -> chatService.addMember(chat.getId(), thirdUserId, creatorId));

    verify(chatRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // =========================================================
  // REMOVE MEMBER
  // =========================================================

  @Test
  void removeMember_shouldRemoveMemberAndPublishEvent() {
    Chat chat = createGroupChat("group006", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));
    when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

    chatService.removeMember(chat.getId(), thirdUserId, creatorId);

    assertFalse(chat.hasMember(thirdUserId));

    verify(chatRepository).save(chat);

    verify(eventPublisher)
        .publish(
            eq(EventType.CHAT_MEMBER_REMOVED),
            any(AggregateId.class),
            any(ChatMemberRemovedEvent.class));
  }

  @Test
  void removeMember_shouldThrowForbidden_whenCurrentUserIsNotAdmin() {
    Chat chat = createGroupChat("group007", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));

    assertThrows(
        ChatException.class,
        () -> chatService.removeMember(chat.getId(), thirdUserId, secondUserId));

    verify(chatRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // =========================================================
  // DELETE CHAT
  // =========================================================

  @Test
  void deleteChat_shouldDeleteMessagesAndChatAndPublishEvent() {
    Chat chat = createGroupChat("group008", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));

    chatService.deleteChat(chat.getId(), creatorId);

    verify(messageService).deleteAllByChat(chat.getId());
    verify(chatRepository).delete(chat);

    verify(eventPublisher)
        .publish(eq(EventType.CHAT_DELETED), any(AggregateId.class), any(ChatDeletedEvent.class));
  }

  @Test
  void deleteChat_shouldThrowForbidden_whenCurrentUserIsNotAdmin() {
    Chat chat = createGroupChat("group009", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));

    assertThrows(ChatException.class, () -> chatService.deleteChat(chat.getId(), secondUserId));

    verifyNoInteractions(messageService, eventPublisher);
    verify(chatRepository, never()).delete(any());
  }

  // =========================================================
  // LEAVE CHAT
  // =========================================================

  @Test
  void leaveChat_shouldRemoveMemberAndPublishEvent() {
    Chat chat = createGroupChat("group010", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));
    when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

    chatService.leaveChat(chat.getId(), secondUserId);

    assertFalse(chat.hasMember(secondUserId));

    verify(chatRepository).save(chat);

    verify(eventPublisher)
        .publish(
            eq(EventType.CHAT_MEMBER_LEFT), any(AggregateId.class), any(ChatMemberLeftEvent.class));
  }

  @Test
  void leaveChat_shouldThrowForbidden_whenAdminTriesToLeave() {
    Chat chat = createGroupChat("group011", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));

    assertThrows(ChatException.class, () -> chatService.leaveChat(chat.getId(), creatorId));

    verify(chatRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // =========================================================
  // GET MEMBERS
  // =========================================================

  @Test
  void getMembers_shouldReturnMembers_whenUserIsParticipant() {
    Chat chat = createGroupChat("group012", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));

    var result = chatService.getMembers(chat.getId(), creatorId);

    assertEquals(3, result.size());
    assertTrue(result.stream().anyMatch(member -> member.user().id().equals(creatorId)));
  }

  @Test
  void getMembers_shouldThrowForbidden_whenUserIsNotParticipant() {
    Chat chat = createGroupChat("group013", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));

    assertThrows(
        ForbiddenException.class,
        () -> chatService.getMembers(chat.getId(), createUser("user006").getId()));
  }

  // =========================================================
  // RENAME CHAT
  // =========================================================

  @Test
  void renameChat_shouldRenameAndPublishEvent() {
    Chat chat = createGroupChat("group014", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));
    when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

    chatService.renameChat(chat.getId(), new RenameChatCommand("New group name"), creatorId);

    assertEquals("New group name", chat.getName());

    verify(chatRepository).save(chat);

    verify(eventPublisher)
        .publish(eq(EventType.CHAT_RENAMED), any(AggregateId.class), any(ChatRenamedEvent.class));
  }

  @Test
  void renameChat_shouldThrowForbidden_whenCurrentUserIsNotAdmin() {
    Chat chat = createGroupChat("group015", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));

    assertThrows(
        ChatException.class,
        () ->
            chatService.renameChat(chat.getId(), new RenameChatCommand("New name"), secondUserId));

    verify(chatRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // =========================================================
  // IS PARTICIPANT
  // =========================================================

  @Test
  void isParticipant_shouldReturnTrue_whenUserIsMember() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, creatorId)).thenReturn(true);

    assertTrue(chatService.isParticipant(chatId, creatorId));

    verify(chatMemberRepository).existsByChatIdAndUserId(chatId, creatorId);
  }

  @Test
  void isParticipant_shouldReturnFalse_whenUserIsNotMember() {
    when(chatMemberRepository.existsByChatIdAndUserId(chatId, creatorId)).thenReturn(false);

    assertFalse(chatService.isParticipant(chatId, creatorId));
  }

  @Test
  void addMember_shouldThrowChatException_whenCurrentUserIsNotAdmin() {

    Chat chat = createGroupChat("group016", creator, secondUser, thirdUser);

    when(chatRepository.findByIdWithMembers(chat.getId())).thenReturn(Optional.of(chat));

    assertThrows(
        ChatException.class, () -> chatService.addMember(chat.getId(), thirdUserId, secondUserId));

    verify(userRepository, never()).findById(thirdUserId);
    verify(idGenerator, never()).generate();
    verify(chatRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void getUserChats_shouldReturnOnlyPageSizeChats_whenMoreChatsAvailable() {
    CursorPageQuery<ChatId> query = new CursorPageQuery<>(null, null, 2);

    Chat firstChat = createGroupChat("page001", creator, secondUser, thirdUser);
    Chat secondChat = createGroupChat("page002", creator, secondUser, thirdUser);
    Chat thirdChat = createGroupChat("page003", creator, secondUser, thirdUser);

    ChatId firstId = firstChat.getId();
    ChatId secondId = secondChat.getId();
    ChatId thirdId = thirdChat.getId();

    when(chatMemberRepository.findFirstPageIds(creatorId, 3))
        .thenReturn(List.of(firstId, secondId, thirdId));

    when(chatRepository.findByIdsWithMembers(List.of(firstId, secondId)))
        .thenReturn(List.of(firstChat, secondChat));

    when(messageRepository.findChatListData(creatorId, List.of(firstId, secondId)))
        .thenReturn(List.of());

    var result = chatService.getUserChats(creatorId, query);

    assertEquals(2, result.content().size());
    assertEquals(firstId, result.content().get(0).id());
    assertEquals(secondId, result.content().get(1).id());

    assertTrue(result.hasNext());
    assertNotNull(result.nextCursor());

    verify(chatRepository).findByIdsWithMembers(List.of(firstId, secondId));
    verify(messageRepository).findChatListData(creatorId, List.of(firstId, secondId));
  }

  @Test
  void getUserChats_shouldUseLastMessageAt_whenCreatingNextCursor() {
    CursorPageQuery<ChatId> query = new CursorPageQuery<>(null, null, 2);

    Instant createdAt = Instant.parse("2026-11-20T10:00:00Z");
    Instant lastMessageAt = Instant.parse("2026-11-25T15:30:00Z");

    Chat firstChat = createGroupChat("cursor001", creator, secondUser, thirdUser);

    Chat lastChat =
        Chat.reconstitute(
            new ChatId(uuid("cursor002")),
            "Test group",
            ChatType.GROUP,
            new HashSet<>(firstChat.getMembers()),
            createdAt,
            lastMessageAt,
            null);

    ChatId firstId = firstChat.getId();
    ChatId lastId = lastChat.getId();

    Chat thirdChat = createGroupChat("cursor003", creator, secondUser, thirdUser);

    when(chatMemberRepository.findFirstPageIds(creatorId, 3))
        .thenReturn(List.of(firstId, lastId, thirdChat.getId()));

    when(chatRepository.findByIdsWithMembers(List.of(firstId, lastId)))
        .thenReturn(List.of(firstChat, lastChat));

    when(messageRepository.findChatListData(creatorId, List.of(firstId, lastId)))
        .thenReturn(List.of());

    var result = chatService.getUserChats(creatorId, query);

    assertTrue(result.hasNext());
    assertNotNull(result.nextCursor());

    assertEquals(lastMessageAt, result.nextCursor().time());
    assertEquals(lastId, result.nextCursor().id());
  }

  @Test
  void getUserChats_shouldUseCreatedAt_whenLastMessageAtIsNull() {
    CursorPageQuery<ChatId> query = new CursorPageQuery<>(null, null, 2);

    Instant createdAt = Instant.parse("2026-11-20T10:00:00Z");

    Chat firstChat = createGroupChat("cursor004", creator, secondUser, thirdUser);

    Chat lastChat =
        Chat.reconstitute(
            new ChatId(uuid("cursor005")),
            "Test group",
            ChatType.GROUP,
            new HashSet<>(firstChat.getMembers()),
            createdAt,
            null,
            null);

    Chat thirdChat = createGroupChat("cursor006", creator, secondUser, thirdUser);

    ChatId firstId = firstChat.getId();
    ChatId lastId = lastChat.getId();

    when(chatMemberRepository.findFirstPageIds(creatorId, 3))
        .thenReturn(List.of(firstId, lastId, thirdChat.getId()));

    when(chatRepository.findByIdsWithMembers(List.of(firstId, lastId)))
        .thenReturn(List.of(firstChat, lastChat));

    when(messageRepository.findChatListData(creatorId, List.of(firstId, lastId)))
        .thenReturn(List.of());

    var result = chatService.getUserChats(creatorId, query);

    assertTrue(result.hasNext());
    assertNotNull(result.nextCursor());

    assertEquals(createdAt, result.nextCursor().time());
    assertEquals(lastId, result.nextCursor().id());
  }

  @Test
  void getUserChats_shouldFetchNextPage_whenCursorIsProvided() {
    Instant cursorTime = Instant.parse("2026-11-25T12:00:00Z");
    ChatId cursorId = new ChatId(uuid("cursor-page"));

    CursorPageQuery<ChatId> query = new CursorPageQuery<>(cursorId, cursorTime, 10);

    Chat firstChat = createGroupChat("next-page001", creator, secondUser, thirdUser);
    Chat secondChat = createGroupChat("next-page002", creator, secondUser, thirdUser);

    ChatId firstId = firstChat.getId();
    ChatId secondId = secondChat.getId();

    when(chatMemberRepository.findNextPageIds(creatorId, cursorTime, cursorId, 11))
        .thenReturn(List.of(firstId, secondId));

    // Repository deliberately returns chats in reverse order.
    when(chatRepository.findByIdsWithMembers(List.of(firstId, secondId)))
        .thenReturn(List.of(secondChat, firstChat));

    when(messageRepository.findChatListData(creatorId, List.of(firstId, secondId)))
        .thenReturn(List.of());

    var result = chatService.getUserChats(creatorId, query);

    assertEquals(2, result.content().size());
    assertEquals(firstId, result.content().get(0).id());
    assertEquals(secondId, result.content().get(1).id());

    assertFalse(result.hasNext());
    assertNull(result.nextCursor());

    verify(chatMemberRepository).findNextPageIds(creatorId, cursorTime, cursorId, 11);
    verify(chatMemberRepository, never()).findFirstPageIds(any(), anyInt());
  }

  // =========================================================
  // TEST FIXTURES
  // =========================================================

  private User createUser(String handle) {
    UserId userId = new UserId(uuid(handle));

    return User.create(
        userId,
        new Handle(handle),
        new Username(handle),
        new Email(handle + "@mail.com"),
        new PasswordHash("password123"),
        Role.USER);
  }

  private Chat createPrivateChat() {
    ChatMember creatorMember =
        ChatMember.create(
            new ChatMemberId(uuid("private-creator-member")), creator, ChatRole.ADMIN);

    ChatMember secondMember =
        ChatMember.create(
            new ChatMemberId(uuid("private-second-member")), secondUser, ChatRole.MEMBER);

    return Chat.createPrivate(chatId, creatorMember, secondMember);
  }

  private Chat createGroupChat(String id, User admin, User member1, User member2) {

    ChatId groupId = new ChatId(uuid(id));

    List<ChatMember> members =
        List.of(
            ChatMember.create(new ChatMemberId(uuid(id + "-admin")), admin, ChatRole.ADMIN),
            ChatMember.create(new ChatMemberId(uuid(id + "-member1")), member1, ChatRole.MEMBER),
            ChatMember.create(new ChatMemberId(uuid(id + "-member2")), member2, ChatRole.MEMBER));

    return Chat.createGroup(groupId, "Test group", members);
  }

  private UUID uuid(String value) {
    return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
  }

  private void stubGeneratedIds() {
    when(idGenerator.generate())
        .thenAnswer(invocation -> uuid("generated-" + idCounter.incrementAndGet()));
  }
}
