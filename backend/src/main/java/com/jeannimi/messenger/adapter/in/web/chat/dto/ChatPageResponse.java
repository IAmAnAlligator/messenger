package com.jeannimi.messenger.adapter.in.web.chat.dto;

import com.jeannimi.messenger.adapter.in.web.pagination.CursorDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Paginated response containing chats.")
public record ChatPageResponse(
    @Schema(description = "List of chats.", requiredMode = Schema.RequiredMode.REQUIRED)
        List<ChatDto> content,
    @Schema(
            description = "Cursor for retrieving the next page. Null if there are no more pages.",
            nullable = true)
        CursorDto nextCursor,
    @Schema(description = "Indicates whether another page is available.", example = "false")
        boolean hasNext) {}
