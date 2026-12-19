package com.jeannimi.messenger.adapter.in.web.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Public user profile information.")
public record UserProfileResponse(
    @Schema(
            description = "Unique identifier of the user.",
            example = "550e8400-e29b-41d4-a716-446655440000")
        UUID id,
    @Schema(description = "Username displayed in the application.", example = "Alex")
        String username,
    @Schema(description = "Unique user handle.", example = "aleabcd") String handle) {}
