package com.jeannimi.messenger.adapter.in.web.message;

import com.jeannimi.messenger.adapter.in.security.CustomUserDetails;
import com.jeannimi.messenger.adapter.in.web.exception.ErrorResponse;
import com.jeannimi.messenger.adapter.in.web.mapper.CursorPaginationMapper;
import com.jeannimi.messenger.adapter.in.web.message.dto.MessageDto;
import com.jeannimi.messenger.adapter.in.web.message.dto.MessagePageResponse;
import com.jeannimi.messenger.adapter.in.web.message.dto.MessageSendRequest;
import com.jeannimi.messenger.adapter.in.web.message.mapper.FileDownloadMapper;
import com.jeannimi.messenger.adapter.in.web.message.mapper.FileUploadMapper;
import com.jeannimi.messenger.adapter.in.web.pagination.CursorDto;
import com.jeannimi.messenger.adapter.in.web.pagination.CursorPageRequest;
import com.jeannimi.messenger.adapter.in.web.pagination.CursorPageResponse;
import com.jeannimi.messenger.application.common.pagination.CursorPageQuery;
import com.jeannimi.messenger.application.common.pagination.CursorPageResult;
import com.jeannimi.messenger.application.message.dto.FileDownloadResult;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import com.jeannimi.messenger.application.message.service.MessageService;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.message.MessageId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/chats/{chatId}/messages")
@RequiredArgsConstructor
@Tag(
    name = "Messages",
    description = "Chat message operations, including file uploads and downloads.")
public class MessageController {

  private final MessageService messageService;
  private final CursorPaginationMapper cursorMapper;
  private final FileUploadMapper fileUploadMapper;
  private final FileDownloadMapper fileDownloadMapper;

  @Operation(
      summary = "Download message thumbnail",
      description =
          "Returns the thumbnail associated with a message. The authenticated user must have access to the chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Thumbnail retrieved successfully.",
        content =
            @Content(mediaType = "image/*", schema = @Schema(type = "string", format = "binary"))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid UUID format in path parameters.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Invalid UUID format for parameter: messageId",
                  "status": 400,
                  "timestamp": "2026-12-19T12:10:14.073861926Z"
                }
                """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "User does not have access to the chat or message.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "You are not a member of this chat",
                  "status": 403,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat, message, or thumbnail not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Chat not found",
                  "status": 404,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """)))
  })
  @GetMapping("/{messageId}/file/thumbnail")
  public ResponseEntity<Resource> getThumbnail(
      @Parameter(description = "Chat ID.", required = true) @PathVariable UUID chatId,
      @Parameter(description = "Message ID.", required = true) @PathVariable UUID messageId,
      @AuthenticationPrincipal CustomUserDetails user) {
    FileDownloadResult result =
        messageService.getThumbnail(new ChatId(chatId), new MessageId(messageId), user.id());

    return fileDownloadMapper.toInlineResponse(result);
  }

  @Operation(
      summary = "Download message file",
      description =
          "Downloads the original file attached to a message. The authenticated user must have access to the chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "File retrieved successfully.",
        content =
            @Content(
                mediaType = "application/octet-stream",
                schema = @Schema(type = "string", format = "binary"))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid UUID format in path parameters.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Invalid UUID format for parameter: messageId",
                  "status": 400,
                  "timestamp": "2026-12-19T12:10:14.073861926Z"
                }
                """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "User does not have access to the chat or message.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "You are not a member of this chat",
                  "status": 403,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat, message, or file not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Chat not found",
                  "status": 404,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """)))
  })
  @GetMapping("/{messageId}/file")
  public ResponseEntity<InputStreamResource> getFile(
      @Parameter(description = "Chat ID.", required = true) @PathVariable UUID chatId,
      @Parameter(description = "Message ID.", required = true) @PathVariable UUID messageId,
      @AuthenticationPrincipal CustomUserDetails user) {
    FileDownloadResult result =
        messageService.getFile(new ChatId(chatId), new MessageId(messageId), user.id());

    return fileDownloadMapper.toResponse(result);
  }

  @Operation(
      summary = "Send a file",
      description = "Uploads a file and sends it as a message in the specified chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "File uploaded and message created.",
        content =
            @Content(
                schema = @Schema(implementation = MessageDto.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "id": "01a28e19-d29e-7f9d-bcc8-60db70a1376d",
                  "chatId": "01a25090-735b-75b6-af1c-6d58e7ae53b1",
                  "sender": {
                    "id": "01a21883-f528-7678-91e4-0ea6013f7558",
                    "handle": "7ewngp0",
                    "username": "Alex",
                    "role": "USER"
                  },
                  "content": null,
                  "createdAt": "2026-12-16T15:30:00.516019951Z",
                  "attachment": {
                    "id": "01a28e19-d29e-7c0c-bcc8-60db70a1376d",
                    "originalFileName": "Screenshot_20261212_145356.png",
                    "contentType": "image/png",
                    "size": 751623,
                    "url": "/api/chats/01a25090-735b-75b6-af1c-6d58e7ae53b1/messages/01a28e19-d29e-7f9d-bcc8-60db70a1376d/file"
                  }
                }
                """))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid UUID format in path parameters.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Invalid UUID format for parameter: chatId",
                  "status": 400,
                  "timestamp": "2026-12-19T12:10:14.073861926Z"
                }
                """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "User does not have permission to send messages in this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "You are not a member of this chat",
                  "status": 403,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Chat not found",
                  "status": 404,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """))),
    @ApiResponse(
        responseCode = "413",
        description = "Invalid file or request.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "File size exceeds the maximum allowed size",
                  "status": 413,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """)))
  })
  @ResponseStatus(HttpStatus.CREATED)
  @PostMapping("/file")
  public MessageDto sendFile(
      @Parameter(description = "Chat ID.", required = true) @PathVariable UUID chatId,
      @Parameter(
              description = "File to upload.",
              required = true,
              content =
                  @Content(
                      mediaType = "application/octet-stream",
                      schema = @Schema(type = "string", format = "binary")))
          @RequestPart("file")
          MultipartFile file,
      @AuthenticationPrincipal CustomUserDetails user) {
    MessageResult result =
        messageService.sendFile(
            new ChatId(chatId), user.id(), fileUploadMapper.toFileUploadCommand(file));

    return MessageDto.fromResult(result);
  }

  @Operation(
      summary = "Send a text message",
      description = "Creates and sends a text message in the specified chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Message created successfully.",
        content = @Content(schema = @Schema(implementation = MessageDto.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid UUID format in path parameters or invalid message request.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "Invalid UUID",
                      value =
                          """
                  {
                    "message": "Invalid UUID format for parameter: chatId",
                    "status": 400,
                    "timestamp": "2026-12-19T12:10:14.073861926Z"
                  }
                  """),
                  @ExampleObject(
                      name = "Invalid request",
                      value =
                          """
                  {
                    "message": "Field content: Message content is required",
                    "status": 400,
                    "timestamp": "2026-12-16T15:30:00.516019951Z"
                  }
                  """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "User does not have permission to send messages in this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "You are not a member of this chat",
                  "status": 403,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Chat not found",
                  "status": 404,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """)))
  })
  @ResponseStatus(HttpStatus.CREATED)
  @PostMapping
  public MessageDto sendMessage(
      @Parameter(description = "Chat ID.", required = true) @PathVariable UUID chatId,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Message content.",
              required = true,
              content = @Content(schema = @Schema(implementation = MessageSendRequest.class)))
          @Valid
          @RequestBody
          MessageSendRequest request,
      @AuthenticationPrincipal CustomUserDetails user) {
    MessageResult result =
        messageService.sendMessage(new ChatId(chatId), user.id(), request.content());

    return MessageDto.fromResult(result);
  }

  @Operation(
      summary = "Get chat messages",
      description =
          """
          Returns a cursor-paginated list of messages from the specified chat.
          Use the nextCursor from the previous response to retrieve the next page.
          """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Messages retrieved successfully.",
        content = @Content(schema = @Schema(implementation = MessagePageResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Invalid UUID format in path parameters or invalid pagination parameters or cursor.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "Invalid UUID",
                      value =
                          """
                  {
                    "message": "Invalid UUID format for parameter: chatId",
                    "status": 400,
                    "timestamp": "2026-12-19T12:10:14.073861926Z"
                  }
                  """),
                  @ExampleObject(
                      name = "Invalid pagination parameter",
                      value =
                          """
                  {
                    "message": "Field limit: limit must be positive",
                    "status": 400,
                    "timestamp": "2026-12-16T15:30:00.516019951Z"
                  }
                  """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "User does not have access to the chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "You are not a member of this chat",
                  "status": 403,
                  "timestamp": "2026-12-18T15:49:28.946961809Z"
                }
                """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Chat not found",
                  "status": 404,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """)))
  })
  @GetMapping
  public CursorPageResponse<MessageDto, CursorDto> getMessages(
      @Parameter(description = "Chat ID.", required = true) @PathVariable UUID chatId,
      @Valid @ModelAttribute CursorPageRequest request,
      @AuthenticationPrincipal CustomUserDetails user) {
    CursorPageQuery<MessageId> query = cursorMapper.toQuery(request, MessageId::new);

    CursorPageResult<MessageResult, MessageId> result =
        messageService.getMessages(new ChatId(chatId), user.id(), query);

    return new CursorPageResponse<>(
        result.content().stream().map(MessageDto::fromResult).toList(),
        cursorMapper.toDto(result.nextCursor()),
        result.hasNext());
  }

  @Operation(
      summary = "Get a message",
      description = "Returns a message by its ID from the specified chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Message retrieved successfully.",
        content = @Content(schema = @Schema(implementation = MessageDto.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid UUID format in path parameters.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Invalid UUID format for parameter: messageId",
                  "status": 400,
                  "timestamp": "2026-12-19T12:10:14.073861926Z"
                }
                """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "User does not have access to the chat or message.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "You are not a member of this chat",
                  "status": 403,
                  "timestamp": "2026-12-18T15:49:28.946961809Z"
                }
                """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat or message not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Chat not found",
                  "status": 404,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """)))
  })
  @GetMapping("/{messageId}")
  public MessageDto getMessage(
      @Parameter(description = "Chat ID.", required = true) @PathVariable UUID chatId,
      @Parameter(description = "Message ID.", required = true) @PathVariable UUID messageId,
      @AuthenticationPrincipal CustomUserDetails user) {
    MessageResult result =
        messageService.getMessage(new ChatId(chatId), new MessageId(messageId), user.id());

    return MessageDto.fromResult(result);
  }

  @Operation(
      summary = "Delete a message",
      description =
          "Deletes a message from the specified chat. The user must be authorized to delete the message.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Message deleted successfully."),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid UUID format in path parameters.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Invalid UUID format for parameter: messageId",
                  "status": 400,
                  "timestamp": "2026-12-19T12:10:14.073861926Z"
                }
                """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "User does not have permission to delete the message.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "You are not a member of this chat",
                  "status": 403,
                  "timestamp": "2026-12-18T15:49:28.946961809Z"
                }
                """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat or message not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "message": "Chat not found",
                  "status": 404,
                  "timestamp": "2026-12-16T15:30:00.516019951Z"
                }
                """)))
  })
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @DeleteMapping("/{messageId}")
  public void deleteMessage(
      @Parameter(description = "Chat ID.", required = true) @PathVariable UUID chatId,
      @Parameter(description = "Message ID.", required = true) @PathVariable UUID messageId,
      @AuthenticationPrincipal CustomUserDetails user) {
    messageService.deleteMessage(new ChatId(chatId), new MessageId(messageId), user.id());
  }
}
