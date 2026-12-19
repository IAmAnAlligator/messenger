package com.jeannimi.messenger.adapter.in.web.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request to register a Web Push subscription.")
public record WebPushSubscriptionRequest(
    @Schema(
            description = "Push service endpoint URL.",
            example = "https://example.push.service/send/123456",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "must not be blank")
        String endpoint,
    @Schema(
            description = "Client public key used for Web Push message encryption (p256dh).",
            example = "BEl62iUYgUivxIkv69yViEuiBIa40HI5...",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "must not be blank")
        String p256dh,
    @Schema(
            description = "Authentication secret used for Web Push message encryption.",
            example = "tBHItJI5svbpez7KI4z9WQ",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "must not be blank")
        String auth) {}
