package com.jeannimi.messenger.adapter.in.web.message.dto;

import com.jeannimi.messenger.domain.message.MessageConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to send a text message.")
public record MessageSendRequest(
    @Schema(
            description = "Text content of the message. Must not be blank.",
            example = "Hello! How are you?",
            minLength = 1,
            maxLength = MessageConstants.MAX_CONTENT_LENGTH,
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "Message content is required")
        @Size(
            max = MessageConstants.MAX_CONTENT_LENGTH,
            message = "Message must not exceed {max} characters")
        String content) {}
