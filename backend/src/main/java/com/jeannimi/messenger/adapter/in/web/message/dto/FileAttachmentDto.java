package com.jeannimi.messenger.adapter.in.web.message.dto;

import com.jeannimi.messenger.application.message.dto.FileAttachmentResult;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.message.MessageId;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "File attachment metadata included in a message.")
public record FileAttachmentDto(
    @Schema(
            description = "Unique identifier of the attachment.",
            example = "550e8400-e29b-41d4-a716-446655440000",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID id,
    @Schema(
            description = "Original name of the uploaded file.",
            example = "document.pdf",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String originalFileName,
    @Schema(
            description = "MIME type of the uploaded file.",
            example = "application/pdf",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String contentType,
    @Schema(
            description = "File size in bytes.",
            example = "102400",
            minimum = "0",
            requiredMode = Schema.RequiredMode.REQUIRED)
        long size,
    @Schema(
            description = "Relative URL for downloading the original file.",
            example =
                "/api/chats/550e8400-e29b-41d4-a716-446655440000/messages/550e8400-e29b-41d4-a716-446655440001/file",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String url) {

  public static FileAttachmentDto fromResult(
      FileAttachmentResult result, ChatId chatId, MessageId messageId) {
    return new FileAttachmentDto(
        result.id().value(),
        result.originalFileName(),
        result.contentType(),
        result.size(),
        buildUrl(chatId, messageId));
  }

  private static String buildUrl(ChatId chatId, MessageId messageId) {
    return "/api/chats/" + chatId.value() + "/messages/" + messageId.value() + "/file";
  }
}
