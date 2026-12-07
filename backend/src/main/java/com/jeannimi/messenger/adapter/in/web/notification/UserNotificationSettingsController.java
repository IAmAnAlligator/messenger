package com.jeannimi.messenger.adapter.in.web.notification;

import com.jeannimi.messenger.adapter.in.security.CustomUserDetails;
import com.jeannimi.messenger.adapter.in.web.notification.dto.UpdateNotificationSettingsRequest;
import com.jeannimi.messenger.adapter.in.web.notification.dto.UserNotificationSettingsResponse;
import com.jeannimi.messenger.application.exception.BadRequestException;
import com.jeannimi.messenger.application.notification.dto.UserNotificationSettingsResult;
import com.jeannimi.messenger.application.port.in.UserNotificationSettingsUseCase;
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
public class UserNotificationSettingsController {

  private final UserNotificationSettingsUseCase settingsUseCase;

  @GetMapping
  public UserNotificationSettingsResponse getSettings(
      @AuthenticationPrincipal CustomUserDetails user) {

    UserNotificationSettingsResult result = settingsUseCase.getSettings(user.id());

    return toResponse(result);
  }

  @ResponseStatus(HttpStatus.OK)
  @PatchMapping
  public UserNotificationSettingsResponse updateSettings(
      @AuthenticationPrincipal CustomUserDetails user,
      @RequestBody UpdateNotificationSettingsRequest request) {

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
