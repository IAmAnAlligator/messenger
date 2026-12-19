package com.jeannimi.messenger.adapter.in.web.chat.dto;

import com.jeannimi.messenger.adapter.in.web.user.dto.UserDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Latest message information displayed in a chat.")
public record LastMessageDto(
    @Schema(
            description = "Unique identifier of the message.",
            example = "550e8400-e29b-41d4-a716-446655440000")
        UUID id,
    @Schema(description = "User who sent the message.") UserDto sender,
    @Schema(description = "Message text.", example = "Hello, everyone!") String content,
    @Schema(
            description = "Timestamp when the message was created.",
            example = "2026-12-16T15:30:00.516019951Z")
        Instant createdAt,
    @Schema(
            description = "Attachment metadata. Null if the message has no attachment.",
            nullable = true)
        LastMessageAttachmentDto attachment) {}
