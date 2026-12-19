package com.jeannimi.messenger.adapter.in.web.pagination;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Cursor-paginated response.")
public record CursorPageResponse<T, C>(
    @Schema(description = "Items returned in the current page.") List<T> content,
    @Schema(
            description =
                "Cursor to use when requesting the next page. Null if there are no more pages.",
            nullable = true)
        C nextCursor,
    @Schema(description = "Indicates whether another page is available.", example = "false")
        boolean hasNext) {}
