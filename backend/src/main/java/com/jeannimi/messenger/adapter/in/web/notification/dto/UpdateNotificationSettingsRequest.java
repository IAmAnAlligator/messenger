package com.jeannimi.messenger.adapter.in.web.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to partially update notification settings.")
public record UpdateNotificationSettingsRequest(
    @Schema(
            description = "Enable Web Push notifications for private chats.",
            example = "true",
            nullable = true)
        Boolean webPushPrivateChatsEnabled,
    @Schema(
            description = "Enable Web Push notifications for group chats.",
            example = "true",
            nullable = true)
        Boolean webPushGroupChatsEnabled,
    @Schema(
            description = "Enable email notifications for private chats.",
            example = "false",
            nullable = true)
        Boolean emailPrivateChatsEnabled,
    @Schema(
            description = "Enable email notifications for group chats.",
            example = "false",
            nullable = true)
        Boolean emailGroupChatsEnabled) {

  public boolean isEmpty() {
    return webPushPrivateChatsEnabled == null
        && webPushGroupChatsEnabled == null
        && emailPrivateChatsEnabled == null
        && emailGroupChatsEnabled == null;
  }
}
