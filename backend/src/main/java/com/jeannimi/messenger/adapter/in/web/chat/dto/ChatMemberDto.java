package com.jeannimi.messenger.adapter.in.web.chat.dto;

import com.jeannimi.messenger.adapter.in.web.user.dto.UserDto;
import com.jeannimi.messenger.domain.chat.ChatRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Chat member information.")
public record ChatMemberDto(
    @Schema(description = "User profile of the chat member.") UserDto user,
    @Schema(description = "Role of the member within the chat.", example = "ADMIN")
        ChatRole chatRole,
    @Schema(
            description = "Timestamp when the user joined the chat.",
            example = "2026-12-16T15:30:00.516019951Z")
        Instant joinedAt,
    @Schema(
            description =
                "ID of the last message read by this member. Null if no message has been read.",
            example = "550e8400-e29b-41d4-a716-446655440000",
            nullable = true)
        UUID lastReadMessageId) {}
