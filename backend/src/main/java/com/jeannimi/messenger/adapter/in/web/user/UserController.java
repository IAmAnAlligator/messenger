package com.jeannimi.messenger.adapter.in.web.user;

import com.jeannimi.messenger.adapter.in.security.CustomUserDetails;
import com.jeannimi.messenger.adapter.in.web.exception.ErrorResponse;
import com.jeannimi.messenger.adapter.in.web.user.dto.UserDto;
import com.jeannimi.messenger.adapter.in.web.user.dto.UserProfileResponse;
import com.jeannimi.messenger.application.user.dto.UserResult;
import com.jeannimi.messenger.application.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Validated
@Tag(name = "Users", description = "User profile and search operations")
public class UserController {

  private final UserService userService;

  @GetMapping("/me")
  @Operation(
      summary = "Get current user profile",
      description = "Returns the profile of the currently authenticated user.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "User profile retrieved successfully",
        content = @Content(schema = @Schema(implementation = UserProfileResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  public UserProfileResponse me(@AuthenticationPrincipal CustomUserDetails user) {
    UserResult result = userService.getCurrentUser(user.id());
    return toProfileResponse(result);
  }

  @GetMapping("/search")
  @Operation(
      summary = "Search users",
      description =
          """
          Searches for users by username or handle.
          The search query must contain between 2 and 25 characters.
          The currently authenticated user is excluded from the results.
          """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Users retrieved successfully",
        content = @Content(array = @ArraySchema(schema = @Schema(implementation = UserDto.class)))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid search query",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  public List<UserDto> searchUsers(
      @Parameter(
              description = "Username or handle search query.",
              example = "alex",
              required = true,
              schema = @Schema(minLength = 2, maxLength = 25))
          @RequestParam
          @NotBlank
          @Size(min = 2, max = 25)
          String query,
      @AuthenticationPrincipal CustomUserDetails user) {

    return userService.searchUsers(query.trim(), user.id()).stream().map(this::toDto).toList();
  }

  private UserProfileResponse toProfileResponse(UserResult result) {
    return new UserProfileResponse(result.id().value(), result.username(), result.handle());
  }

  private UserDto toDto(UserResult result) {
    return new UserDto(result.id().value(), result.handle(), result.username(), result.role());
  }
}
