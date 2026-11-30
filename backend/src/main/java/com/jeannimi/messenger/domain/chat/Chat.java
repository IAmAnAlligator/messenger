package com.jeannimi.messenger.domain.chat;

import com.jeannimi.messenger.domain.exception.ChatError;
import com.jeannimi.messenger.domain.exception.ChatException;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.Getter;

@Getter
public final class Chat {

  private final ChatId id;

  private String name;
  private final ChatType type;
  private final Set<ChatMember> members;

  private final Instant createdAt;
  private Instant lastMessageAt;
  private final String privateKey;

  private Chat(
      ChatId id,
      String name,
      ChatType type,
      Set<ChatMember> members,
      Instant createdAt,
      Instant lastMessageAt,
      String privateKey) {

    this.id = Objects.requireNonNull(id, "id");
    this.name = name;
    this.type = Objects.requireNonNull(type, "type");
    this.members = new HashSet<>(Objects.requireNonNull(members, "members"));
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.lastMessageAt = lastMessageAt;
    this.privateKey = privateKey;
  }

  public static Chat reconstitute(
      ChatId id,
      String name,
      ChatType type,
      Set<ChatMember> members,
      Instant createdAt,
      Instant lastMessageAt,
      String privateKey) {

    Chat chat = new Chat(id, name, type, members, createdAt, lastMessageAt, privateKey);

    chat.validateState();

    return chat;
  }

  private void validateState() {

    validateUniqueMembers();

    switch (type) {
      case GROUP -> validateGroup();
      case PRIVATE -> validatePrivate();
    }
  }

  private void validateGroup() {

    if (name == null || name.isBlank()) {
      throw new ChatException(ChatError.CHAT_NAME_EMPTY, "Group chat must have a name");
    }

    if (name.length() > ChatConstants.MAX_CHAT_NAME_LENGTH) {
      throw new ChatException(ChatError.CHAT_NAME_TOO_LONG, "Chat name is too long");
    }

    if (members.isEmpty()) {
      throw new ChatException(
          ChatError.GROUP_MUST_HAVE_MEMBERS, "Group must have at least one member");
    }

    if (members.size() > ChatConstants.MAX_GROUP_MEMBERS) {
      throw new ChatException(
          ChatError.GROUP_MEMBER_LIMIT_EXCEEDED,
          "Group cannot contain more than " + ChatConstants.MAX_GROUP_MEMBERS + " members");
    }

    long adminCount = countAdmins();

    if (adminCount == 0) {
      throw new ChatException(ChatError.GROUP_MUST_HAVE_ADMIN, "Group must have an admin");
    }

    if (adminCount > 1) {
      throw new ChatException(
          ChatError.GROUP_MUST_HAVE_ONE_ADMIN, "Group must have exactly one admin");
    }

    if (privateKey != null) {
      throw new ChatException(
          ChatError.GROUP_CANNOT_HAVE_PRIVATE_KEY, "Group chat cannot have privateKey");
    }
  }

  private void validateUniqueMembers() {

    Set<UserId> userIds = new HashSet<>();

    for (ChatMember member : members) {

      Objects.requireNonNull(member, "Chat member");

      if (!userIds.add(member.getUserId())) {
        throw new ChatException(ChatError.USER_ALREADY_IN_CHAT, "Duplicate user in chat");
      }
    }
  }

  public static Chat createGroup(ChatId id, String name, List<ChatMember> members) {

    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(members, "members");

    String normalizedName = normalizeName(name);
    validateName(normalizedName);

    if (members.size() < ChatConstants.MIN_GROUP_MEMBERS) {
      throw new ChatException(
          ChatError.GROUP_MUST_HAVE_MINIMUM_MEMBERS,
          "Group must contain at least " + ChatConstants.MIN_GROUP_MEMBERS + " members");
    }

    if (members.size() > ChatConstants.MAX_GROUP_MEMBERS) {
      throw new ChatException(
          ChatError.GROUP_MEMBER_LIMIT_EXCEEDED,
          "Group cannot contain more than " + ChatConstants.MAX_GROUP_MEMBERS + " members");
    }

    Set<UserId> userIds = new HashSet<>();

    for (ChatMember member : members) {
      Objects.requireNonNull(member, "Chat member");

      if (!userIds.add(member.getUserId())) {
        throw new ChatException(ChatError.USER_ALREADY_IN_CHAT, "Duplicate user in chat");
      }
    }

    Instant now = Instant.now();

    Chat chat =
        new Chat(id, normalizedName, ChatType.GROUP, new HashSet<>(members), now, null, null);

    chat.validateState();

    return chat;
  }

  public static Chat createPrivate(ChatId id, ChatMember memberA, ChatMember memberB) {

    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(memberA, "memberA");
    Objects.requireNonNull(memberB, "memberB");

    if (memberA.getUserId().equals(memberB.getUserId())) {
      throw new ChatException(
          ChatError.CANNOT_CREATE_PRIVATE_WITH_YOURSELF, "Cannot create chat with yourself");
    }

    String privateKey = buildPrivateKey(memberA.getUserId(), memberB.getUserId());

    Set<ChatMember> members = new HashSet<>();

    members.add(memberA);
    members.add(memberB);

    Instant now = Instant.now();

    Chat chat = new Chat(id, null, ChatType.PRIVATE, members, now, null, privateKey);

    chat.validateState();

    return chat;
  }

  public static String buildPrivateKey(UserId u1, UserId u2) {

    Objects.requireNonNull(u1, "First user id");
    Objects.requireNonNull(u2, "Second user id");

    UserId min = u1.compareTo(u2) <= 0 ? u1 : u2;
    UserId max = u1.compareTo(u2) <= 0 ? u2 : u1;

    return min.value() + ChatConstants.SEPARATOR + max.value();
  }

  public boolean hasMember(UserId userId) {

    Objects.requireNonNull(userId, "userId");

    return members.stream().anyMatch(member -> member.getUserId().equals(userId));
  }

  public void markMessageAdded(Instant messageCreatedAt) {
    Objects.requireNonNull(messageCreatedAt, "messageCreatedAt");

    if (lastMessageAt == null || messageCreatedAt.isAfter(lastMessageAt)) {
      lastMessageAt = messageCreatedAt;
    }
  }

  public boolean isPrivate() {
    return type == ChatType.PRIVATE;
  }

  public void addMember(ChatMember member, UserId currentUserId) {

    Objects.requireNonNull(member, "member");
    Objects.requireNonNull(currentUserId, "currentUserId");

    requireGroup();

    ChatMember currentUser = requireMember(currentUserId);

    requireAdmin(currentUser);

    if (member.isAdmin()) {
      throw new ChatException(
          ChatError.GROUP_MUST_HAVE_ONE_ADMIN, "Cannot add another group admin");
    }

    if (members.size() >= ChatConstants.MAX_GROUP_MEMBERS) {
      throw new ChatException(
          ChatError.GROUP_MEMBER_LIMIT_EXCEEDED,
          "Group cannot contain more than " + ChatConstants.MAX_GROUP_MEMBERS + " members");
    }

    if (hasMember(member.getUserId())) {
      throw new ChatException(ChatError.USER_ALREADY_IN_CHAT, "User already in chat");
    }

    members.add(member);
  }

  public void removeMember(UserId targetUserId, UserId currentUserId) {

    Objects.requireNonNull(targetUserId, "targetUserId");
    Objects.requireNonNull(currentUserId, "currentUserId");

    requireGroup();

    ChatMember currentUser = requireMember(currentUserId);

    requireAdmin(currentUser);

    if (targetUserId.equals(currentUserId)) {
      throw new ChatException(ChatError.CANNOT_REMOVE_YOURSELF, "Cannot remove yourself");
    }

    ChatMember target = requireMember(targetUserId);

    removeMemberInternal(target);
  }

  public void leaveChat(UserId currentUserId) {

    Objects.requireNonNull(currentUserId, "currentUserId");

    requireGroup();

    ChatMember currentUser = requireMember(currentUserId);

    if (currentUser.isAdmin()) {
      throw new ChatException(ChatError.ADMIN_CANNOT_LEAVE, "Admin cannot leave chat");
    }

    removeMemberInternal(currentUser);
  }

  public void renameChat(UserId currentUserId, String chatName) {

    Objects.requireNonNull(currentUserId, "currentUserId");

    requireGroup();

    ChatMember currentUser = requireMember(currentUserId);

    requireAdmin(currentUser);

    String normalizedName = normalizeName(chatName);
    validateName(normalizedName);

    this.name = normalizedName;
  }

  private static String normalizeName(String name) {

    if (name == null) {
      throw new ChatException(ChatError.CHAT_NAME_EMPTY, "Chat name cannot be null");
    }

    return name.trim();
  }

  private static void validateName(String name) {

    if (name.isBlank()) {
      throw new ChatException(ChatError.CHAT_NAME_EMPTY, "Chat name cannot be empty");
    }

    if (name.length() > ChatConstants.MAX_CHAT_NAME_LENGTH) {
      throw new ChatException(ChatError.CHAT_NAME_TOO_LONG, "Chat name is too long");
    }
  }

  public void ensureCanDelete(UserId currentUserId) {

    Objects.requireNonNull(currentUserId, "currentUserId");

    ChatMember currentUser = requireMember(currentUserId);

    if (!isPrivate() && !currentUser.isAdmin()) {
      throw new ChatException(ChatError.ONLY_ADMIN_ALLOWED, "Only admins can do this");
    }
  }

  private long countAdmins() {

    return members.stream().filter(member -> member.getRole() == ChatRole.ADMIN).count();
  }

  private void removeMemberInternal(ChatMember member) {

    if (!members.contains(member)) {
      throw new ChatException(ChatError.MEMBER_NOT_IN_CHAT, "Member not in chat");
    }

    if (member.isAdmin()) {
      throw new ChatException(ChatError.GROUP_MUST_HAVE_ADMIN, "Cannot remove the group admin");
    }

    members.remove(member);
  }

  private void validatePrivate() {

    if (name != null) {
      throw new ChatException(
          ChatError.PRIVATE_CHAT_CANNOT_HAVE_NAME, "Private chat must not have a name");
    }

    if (members.size() != 2) {
      throw new ChatException(
          ChatError.PRIVATE_CHAT_MUST_HAVE_TWO_MEMBERS, "Private chat must have exactly 2 members");
    }

    if (privateKey == null || privateKey.isBlank()) {
      throw new ChatException(
          ChatError.PRIVATE_CHAT_MUST_HAVE_PRIVATE_KEY, "Private chat must have privateKey");
    }

    if (countAdmins() != 1) {
      throw new ChatException(
          ChatError.PRIVATE_CHAT_MUST_HAVE_ONE_ADMIN, "Private chat must have exactly one admin");
    }

    validatePrivateKey();
  }

  private void validatePrivateKey() {

    Iterator<ChatMember> iterator = members.iterator();

    UserId firstUserId = iterator.next().getUserId();
    UserId secondUserId = iterator.next().getUserId();

    String expectedPrivateKey = buildPrivateKey(firstUserId, secondUserId);

    if (!privateKey.equals(expectedPrivateKey)) {
      throw new ChatException(
          ChatError.INVALID_PRIVATE_KEY, "Private key does not match chat members");
    }
  }

  private ChatMember requireMember(UserId userId) {

    return members.stream()
        .filter(member -> member.getUserId().equals(userId))
        .findFirst()
        .orElseThrow(
            () -> new ChatException(ChatError.NOT_CHAT_MEMBER, "Not a member of this chat"));
  }

  private void requireAdmin(ChatMember currentUser) {

    if (!currentUser.isAdmin()) {
      throw new ChatException(ChatError.ONLY_ADMIN_ALLOWED, "Only admins can do this");
    }
  }

  private void requireGroup() {

    if (isPrivate()) {
      throw new ChatException(
          ChatError.PRIVATE_CHAT_OPERATION_NOT_ALLOWED,
          "Operation is not allowed for private chats");
    }
  }

  public void ensureCanAddMember(UserId currentUserId) {

    Objects.requireNonNull(currentUserId, "currentUserId");

    requireGroup();

    ChatMember currentUser = requireMember(currentUserId);

    requireAdmin(currentUser);
  }

  public Set<ChatMember> getMembers() {
    return Collections.unmodifiableSet(members);
  }

  @Override
  public boolean equals(Object o) {

    if (this == o) {
      return true;
    }

    if (!(o instanceof Chat that)) {
      return false;
    }

    return id.equals(that.id);
  }

  @Override
  public int hashCode() {
    return id.hashCode();
  }
}
