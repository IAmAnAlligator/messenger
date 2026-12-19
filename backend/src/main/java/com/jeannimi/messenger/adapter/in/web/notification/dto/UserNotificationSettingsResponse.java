package com.jeannimi.messenger.adapter.in.web.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Notification settings of a user.")
public record UserNotificationSettingsResponse(
    @Schema(
            description = "Whether Web Push notifications are enabled for private chats.",
            example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean webPushPrivateChatsEnabled,
    @Schema(
            description = "Whether Web Push notifications are enabled for group chats.",
            example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean webPushGroupChatsEnabled,
    @Schema(
            description = "Whether email notifications are enabled for private chats.",
            example = "false",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean emailPrivateChatsEnabled,
    @Schema(
            description = "Whether email notifications are enabled for group chats.",
            example = "false",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean emailGroupChatsEnabled,
    @Schema(
            description = "Timestamp when the notification settings were created.",
            example = "2026-11-26T15:40:31.345214Z")
        Instant createdAt,
    @Schema(
            description = "Timestamp when the notification settings were last updated.",
            example = "2026-12-14T10:39:04.070048Z")
        Instant updatedAt) {}
