package com.jeannimi.messenger.adapter.in.web.chat.dto;

import com.jeannimi.messenger.application.chat.dto.LastMessageStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Chat information.")
public record ChatDto(
    @Schema(
            description = "Unique identifier of the chat.",
            example = "550e8400-e29b-41d4-a716-446655440000")
        UUID id,
    @Schema(description = "Name of the chat.", example = "Project Team") String name,
    @Schema(
            description = "Type of the chat.",
            example = "GROUP",
            allowableValues = {"PRIVATE", "GROUP"})
        String type,
    @Schema(description = "Members of the chat.") List<ChatMemberDto> members,
    @Schema(
            description = "Timestamp when the chat was created.",
            example = "2026-12-16T15:30:00.516019951Z")
        Instant createdAt,
    @Schema(
            description = "Timestamp of the latest message. Null if the chat has no messages.",
            example = "null",
            nullable = true)
        Instant lastMessageAt,
    @Schema(
            description = "Latest message in the chat. Null if no messages have been sent.",
            nullable = true)
        LastMessageDto lastMessage,
    @Schema(
            description = "Number of unread messages for the authenticated user.",
            example = "0",
            minimum = "0")
        long unreadCount,
    @Schema(
            description = "Delivery status of the latest message sent by the authenticated user.",
            nullable = true)
        LastMessageStatus lastMessageStatus) {}
