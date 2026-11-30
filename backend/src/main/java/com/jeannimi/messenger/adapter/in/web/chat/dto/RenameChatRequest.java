package com.jeannimi.messenger.adapter.in.web.chat.dto;

import com.jeannimi.messenger.domain.chat.ChatConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameChatRequest(
    @NotBlank(message = "Chat name cannot be blank")
        @Size(
            min = ChatConstants.MIN_CHAT_NAME_LENGTH,
            max = ChatConstants.MAX_CHAT_NAME_LENGTH,
            message = "Chat name must be between {min} and {max} characters")
        String name) {}
