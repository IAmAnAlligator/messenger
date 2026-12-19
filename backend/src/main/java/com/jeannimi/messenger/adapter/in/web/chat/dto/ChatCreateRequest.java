package com.jeannimi.messenger.adapter.in.web.chat.dto;

import com.jeannimi.messenger.domain.chat.ChatConstants;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to create a group chat.")
public record ChatCreateRequest(
    @Schema(
            description = "Name of the group chat.",
            example = "Project Team",
            minLength = ChatConstants.MIN_CHAT_NAME_LENGTH,
            maxLength = ChatConstants.MAX_CHAT_NAME_LENGTH,
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "Chat name cannot be blank")
        @Size(
            min = ChatConstants.MIN_CHAT_NAME_LENGTH,
            max = ChatConstants.MAX_CHAT_NAME_LENGTH,
            message = "Chat name must be between {min} and {max} characters")
        String name,
    @ArraySchema(
            arraySchema =
                @Schema(
                    description =
                        """
                IDs of users to add to the group chat.
                The authenticated user is automatically added as ADMIN.
                A group chat must contain between 3 and 100 participants,
                including the ADMIN.
                """,
                    requiredMode = Schema.RequiredMode.REQUIRED),
            schema = @Schema(type = "string", format = "uuid"),
            minItems = 2,
            maxItems = ChatConstants.MAX_GROUP_MEMBERS - 1)
        @Size(
            min = 2,
            max = ChatConstants.MAX_GROUP_MEMBERS - 1,
            message =
                "A group chat must contain between 3 and 100 participants, including the ADMIN")
        List<@NotNull(message = "Member id cannot be null") UUID> memberIds) {}
