package com.jeannimi.messenger.adapter.in.web.chat.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Attachment metadata for the latest message.")
public record LastMessageAttachmentDto(
    @Schema(description = "MIME type of the attachment.", example = "image/png")
        String contentType) {}
