package com.jeannimi.messenger.adapter.in.web.notification;

import com.jeannimi.messenger.adapter.in.security.CustomUserDetails;
import com.jeannimi.messenger.adapter.in.web.exception.ErrorResponse;
import com.jeannimi.messenger.adapter.in.web.notification.dto.UpdateNotificationSettingsRequest;
import com.jeannimi.messenger.adapter.in.web.notification.dto.UserNotificationSettingsResponse;
import com.jeannimi.messenger.application.exception.BadRequestException;
import com.jeannimi.messenger.application.notification.dto.UserNotificationSettingsResult;
import com.jeannimi.messenger.application.port.in.UserNotificationSettingsUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications/settings")
@RequiredArgsConstructor
@Tag(
    name = "Notifications",
    description = "Notification preferences and Web Push subscription management.")
public class UserNotificationSettingsController {

  private final UserNotificationSettingsUseCase settingsUseCase;

  @Operation(
      summary = "Get notification settings",
      description = "Returns the notification preferences of the authenticated user.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Notification settings retrieved successfully.",
        content =
            @Content(schema = @Schema(implementation = UserNotificationSettingsResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  @GetMapping
  public UserNotificationSettingsResponse getSettings(
      @AuthenticationPrincipal CustomUserDetails user) {
    UserNotificationSettingsResult result = settingsUseCase.getSettings(user.id());

    return toResponse(result);
  }

  @Operation(
      summary = "Update notification settings",
      description =
          """
            Partially updates the notification preferences of the authenticated user.
            Only the provided settings are updated. At least one setting must be provided.
            """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Notification settings updated successfully.",
        content =
            @Content(schema = @Schema(implementation = UserNotificationSettingsResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid request. At least one notification setting must be provided.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
            {
            	"message": "At least one notification setting must be provided",
            	"status": 400,
            	"timestamp": "2026-12-16T15:30:00.516019951Z"
            }
            """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  @ResponseStatus(HttpStatus.OK)
  @PatchMapping
  public UserNotificationSettingsResponse updateSettings(
      @AuthenticationPrincipal CustomUserDetails user,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Notification settings to update. At least one field must be provided.",
              required = true,
              content =
                  @Content(
                      schema = @Schema(implementation = UpdateNotificationSettingsRequest.class)))
          @RequestBody
          UpdateNotificationSettingsRequest request) {

    if (request == null || request.isEmpty()) {
      throw new BadRequestException("At least one notification setting must be provided");
    }

    UserNotificationSettingsResult result =
        settingsUseCase.updateSettings(
            user.id(),
            request.webPushPrivateChatsEnabled(),
            request.webPushGroupChatsEnabled(),
            request.emailPrivateChatsEnabled(),
            request.emailGroupChatsEnabled());

    return toResponse(result);
  }

  private UserNotificationSettingsResponse toResponse(UserNotificationSettingsResult result) {

    return new UserNotificationSettingsResponse(
        result.webPushPrivateChatsEnabled(),
        result.webPushGroupChatsEnabled(),
        result.emailPrivateChatsEnabled(),
        result.emailGroupChatsEnabled(),
        result.createdAt(),
        result.updatedAt());
  }
}
