package com.jeannimi.messenger.application.chat.command;

import com.jeannimi.messenger.domain.chat.ChatType;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.List;

public record ChatCreateCommand(String name, List<UserId> memberIds, ChatType type) {

  public ChatCreateCommand {
    memberIds = memberIds == null ? List.of() : List.copyOf(memberIds);
  }
}
