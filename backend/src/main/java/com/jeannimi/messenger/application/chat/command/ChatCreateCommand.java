package com.jeannimi.messenger.application.chat.command;

import com.jeannimi.messenger.domain.user.UserId;
import java.util.List;

public record ChatCreateCommand(String name, List<UserId> memberIds) {

  public ChatCreateCommand {
    memberIds = List.copyOf(memberIds);
  }
}
