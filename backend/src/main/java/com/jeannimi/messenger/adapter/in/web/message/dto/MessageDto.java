package com.jeannimi.messenger.adapter.in.web.message.dto;

import com.jeannimi.messenger.adapter.in.web.user.dto.UserDto;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Message information.")
public record MessageDto(
    @Schema(
            description = "Unique identifier of the message.",
            example = "550e8400-e29b-41d4-a716-446655440000",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID id,
    @Schema(
            description = "Identifier of the chat containing the message.",
            example = "550e8400-e29b-41d4-a716-446655440001",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID chatId,
    @Schema(description = "User who sent the message.", requiredMode = Schema.RequiredMode.REQUIRED)
        UserDto sender,
    @Schema(
            description = "Text content of the message. May be null for file-only messages.",
            example = "Hello! How are you?",
            nullable = true)
        String content,
    @Schema(
            description = "Date and time when the message was created.",
            example = "2026-12-16T15:30:00.516019951Z",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
    @Schema(
            description =
                "File attachment associated with the message. Null if the message has no attachment.",
            nullable = true)
        FileAttachmentDto attachment) {

  public static MessageDto fromResult(MessageResult result) {
    return new MessageDto(
        result.id().value(),
        result.chatId().value(),
        UserDto.fromResult(result.sender()),
        result.content(),
        result.createdAt(),
        result.attachment() == null
            ? null
            : FileAttachmentDto.fromResult(result.attachment(), result.chatId(), result.id()));
  }
}
