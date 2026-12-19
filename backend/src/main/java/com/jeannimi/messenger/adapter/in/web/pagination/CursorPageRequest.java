package com.jeannimi.messenger.adapter.in.web.pagination;

import com.jeannimi.messenger.adapter.in.web.pagination.validation.ValidCursorPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.util.UUID;

@ValidCursorPageRequest
@Schema(description = "Cursor-based pagination parameters.")
public record CursorPageRequest(
    @Schema(
            description =
                "ID of the last item from the previous page. Must be provided together with cursorTime.",
            example = "550e8400-e29b-41d4-a716-446655440000")
        UUID cursorId,
    @Schema(
            description =
                "Timestamp of the last item from the previous page. Must be provided together with cursorId.",
            example = "2026-12-16T15:30:00.516019951Z")
        Instant cursorTime,
    @Schema(
            description = "Maximum number of items to return. Must be a positive integer.",
            example = "20",
            defaultValue = "" + CursorPageConstants.DEFAULT_PAGE_SIZE,
            minimum = "1")
        @Positive(message = "limit must be positive")
        Integer limit) {

  public CursorPageRequest {
    if (limit == null) {
      limit = CursorPageConstants.DEFAULT_PAGE_SIZE;
    }
  }
}
