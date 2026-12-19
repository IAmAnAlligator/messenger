package com.jeannimi.messenger.adapter.in.web.pagination;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Cursor identifying the position of the last item in a page.")
public record CursorDto(
    @Schema(description = "Timestamp of the last item.", example = "2026-12-16T15:30:00.516019951Z")
        Instant cursorTime,
    @Schema(description = "ID of the last item.", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID cursorId) {}
