package com.jeannimi.messenger.adapter.in.web.user.dto;

import com.jeannimi.messenger.application.user.dto.UserResult;
import com.jeannimi.messenger.domain.user.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "User information.")
public record UserDto(
    @Schema(
            description = "Unique user identifier.",
            example = "550e8400-e29b-41d4-a716-446655440000")
        UUID id,
    @Schema(description = "Unique user handle.", example = "aleabcd") String handle,
    @Schema(description = "Username displayed in the application.", example = "Alex")
        String username,
    @Schema(description = "User role.", example = "USER") Role role) {
  public static UserDto fromResult(UserResult result) {

    return new UserDto(result.id().value(), result.handle(), result.username(), result.role());
  }
}
