package com.jeannimi.messenger.adapter.in.web.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Registered Web Push subscription.")
public record WebPushSubscriptionResponse(
    @Schema(
            description = "Unique subscription identifier.",
            example = "550e8400-e29b-41d4-a716-446655440000")
        UUID id,
    @Schema(
            description = "Push service endpoint URL.",
            example = "https://example.push.service/send/123456")
        String endpoint,
    @Schema(
            description = "Timestamp when the subscription was registered.",
            example = "2026-12-14T10:38:53.632808Z")
        Instant createdAt,
    @Schema(
            description = "Timestamp when the subscription was last successfully used.",
            example = "2026-12-14T10:39:46.217936Z",
            nullable = true)
        Instant lastUsedAt) {}
