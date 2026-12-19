package com.jeannimi.messenger.adapter.in.web.chat.dto;

import com.jeannimi.messenger.domain.chat.ChatConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to rename a group chat.")
public record RenameChatRequest(
    @Schema(
            description = "New name of the group chat.",
            example = "Development Team",
            minLength = ChatConstants.MIN_CHAT_NAME_LENGTH,
            maxLength = ChatConstants.MAX_CHAT_NAME_LENGTH,
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "Chat name cannot be blank")
        @Size(
            min = ChatConstants.MIN_CHAT_NAME_LENGTH,
            max = ChatConstants.MAX_CHAT_NAME_LENGTH,
            message = "Chat name must be between {min} and {max} characters")
        String name) {}
