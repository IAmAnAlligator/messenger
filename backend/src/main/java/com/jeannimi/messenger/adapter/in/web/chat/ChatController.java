package com.jeannimi.messenger.adapter.in.web.chat;

import com.jeannimi.messenger.adapter.in.security.CustomUserDetails;
import com.jeannimi.messenger.adapter.in.web.chat.dto.ChatCreateRequest;
import com.jeannimi.messenger.adapter.in.web.chat.dto.ChatDto;
import com.jeannimi.messenger.adapter.in.web.chat.dto.ChatMemberDto;
import com.jeannimi.messenger.adapter.in.web.chat.dto.ChatPageResponse;
import com.jeannimi.messenger.adapter.in.web.chat.dto.LastMessageAttachmentDto;
import com.jeannimi.messenger.adapter.in.web.chat.dto.LastMessageDto;
import com.jeannimi.messenger.adapter.in.web.chat.dto.RenameChatRequest;
import com.jeannimi.messenger.adapter.in.web.exception.ErrorResponse;
import com.jeannimi.messenger.adapter.in.web.mapper.CursorPaginationMapper;
import com.jeannimi.messenger.adapter.in.web.pagination.CursorDto;
import com.jeannimi.messenger.adapter.in.web.pagination.CursorPageRequest;
import com.jeannimi.messenger.adapter.in.web.pagination.CursorPageResponse;
import com.jeannimi.messenger.adapter.in.web.user.dto.UserDto;
import com.jeannimi.messenger.adapter.in.web.user.dto.UserProfileResponse;
import com.jeannimi.messenger.application.chat.command.ChatCreateCommand;
import com.jeannimi.messenger.application.chat.command.RenameChatCommand;
import com.jeannimi.messenger.application.chat.dto.ChatMemberResult;
import com.jeannimi.messenger.application.chat.dto.ChatResult;
import com.jeannimi.messenger.application.chat.service.ChatService;
import com.jeannimi.messenger.application.common.pagination.CursorPageQuery;
import com.jeannimi.messenger.application.common.pagination.CursorPageResult;
import com.jeannimi.messenger.application.exception.ChatNotFoundException;
import com.jeannimi.messenger.application.message.dto.LastMessageResult;
import com.jeannimi.messenger.application.user.dto.UserProfileResult;
import com.jeannimi.messenger.domain.chat.ChatId;
import com.jeannimi.messenger.domain.user.UserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chats")
@RequiredArgsConstructor
@Validated
@Tag(name = "Chats", description = "Chat management and membership operations.")
public class ChatController {

  private final ChatService chatService;
  private final CursorPaginationMapper cursorMapper;

  @Operation(
      summary = "Find a private chat",
      description =
          "Returns an existing private chat between the authenticated user and the specified user.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Private chat found.",
        content =
            @Content(
                schema = @Schema(implementation = ChatDto.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "id": "01a25090-735b-75b6-af1c-6d58e7ae53b1",
    "name": null,
    "type": "PRIVATE",
    "members": [
     {
      "user": {
       "id": "01a21883-f528-7678-91e4-0ea6013f7558",
       "handle": "7ewngp0",
       "username": "Alex",
       "role": "USER"
      },
      "chatRole": "ADMIN",
      "joinedAt": "2026-12-07T12:52:53.723668Z",
      "lastReadMessageId": null
     },
     {
      "user": {
       "id": "01a22226-beb1-75a4-b91c-aea1ac63a1b9",
       "handle": "t3lcamt",
       "username": "John",
       "role": "USER"
      },
      "chatRole": "MEMBER",
      "joinedAt": "2026-12-07T12:52:53.723673Z",
      "lastReadMessageId": null
     }
    ],
    "createdAt": "2026-12-07T12:52:53.723760Z",
    "lastMessageAt": "2026-12-14T10:36:30.626124Z",
    "lastMessage": {
     "id": "01a27420-1a21-7e46-a75e-256cf92392b4",
     "sender": {
      "id": "01a21883-f528-7678-91e4-0ea6013f7558",
      "handle": "7ewngp0",
      "username": "Alexey",
      "role": "USER"
     },
     "content": "Hello!",
     "createdAt": "2026-12-14T10:36:30.626124Z",
     "attachment": null
    },
    "unreadCount": 0,
    "lastMessageStatus": "SENT"
  }
  """))),
    @ApiResponse(
        responseCode = "400",
        description = "Request validation failed or group constraints violated.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
    {
    "message": "Invalid UUID format for parameter: userId",
    "status": 400,
    "timestamp": "2026-12-16T15:30:00.516019951Z"
    }
  """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Private chat not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Private chat not found",
    "status": 404,
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """)))
  })
  @GetMapping("/private-with/{userId}")
  public ChatDto findPrivateChat(
      @Parameter(description = "ID of the other user.", required = true) @PathVariable UUID userId,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user) {

    ChatResult result =
        chatService
            .findPrivateChat(user.id(), new UserId(userId))
            .orElseThrow(() -> new ChatNotFoundException("Private chat not found"));

    return toDto(result);
  }

  @Operation(
      summary = "Create a group chat",
      description =
          "Creates a group chat. The authenticated user is automatically added as an administrator. "
              + "The specified member IDs identify the other users to add to the chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Group chat successfully created.",
        content = @Content(schema = @Schema(implementation = ChatDto.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Request validation failed or group constraints violated.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Field memberIds: A group chat must contain between 3 and 100 participants, including the ADMIN",
    "status": 400,
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "One or more specified users were not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "One or more users not found",
    "status": 404,
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """)))
  })
  @ResponseStatus(HttpStatus.CREATED)
  @PostMapping
  public ChatDto createGroupChat(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Group chat creation parameters.",
              required = true,
              content =
                  @Content(
                      schema = @Schema(implementation = ChatCreateRequest.class),
                      examples =
                          @ExampleObject(
                              value =
                                  """
{
"name": "Project Team",
"memberIds": [
  "550e8400-e29b-41d4-a716-446655440000",
  "550e8400-e29b-41d4-a716-446655440001"
]
}
""")))
          @RequestBody
          @Valid
          ChatCreateRequest request,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user) {

    ChatCreateCommand command =
        new ChatCreateCommand(
            request.name(), request.memberIds().stream().map(UserId::new).toList());

    ChatResult result = chatService.createGroupChat(command, user.id());

    return toDto(result);
  }

  @Operation(
      summary = "Get user's chats",
      description =
          "Returns chats in which the authenticated user participates. "
              + "Results are retrieved using cursor-based pagination. "
              + "The maximum page size is limited by the server.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Chat page successfully retrieved.",
        content = @Content(schema = @Schema(implementation = ChatPageResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid pagination parameters.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
        {
        "message": "Field cursorTime: cursorTime is required when cursorId is provided",
        "status": 400,
        "timestamp": "2026-12-16T15:30:00.516019951Z"
        }
       """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  @GetMapping
  public CursorPageResponse<ChatDto, CursorDto> getUserChats(
      @ParameterObject @Valid @ModelAttribute CursorPageRequest request,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user) {

    CursorPageQuery<ChatId> query = cursorMapper.toQuery(request, ChatId::new);

    CursorPageResult<ChatResult, ChatId> result = chatService.getUserChats(user.id(), query);

    return toDto(result);
  }

  @Operation(
      summary = "Get a chat",
      description = "Returns chat details. The authenticated user must be a member of the chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Chat successfully retrieved.",
        content = @Content(schema = @Schema(implementation = ChatDto.class))),
    @ApiResponse(
        responseCode = "400",
        description = "The chat ID is not a valid UUID.",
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
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "The user is not a member of this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Not a member of this chat",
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
  @GetMapping("/{chatId}")
  public ChatDto getChat(
      @Parameter(description = "ID of the chat.", required = true) @PathVariable UUID chatId,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user) {

    ChatResult result = chatService.getChat(new ChatId(chatId), user.id());

    return toDto(result);
  }

  @Operation(
      summary = "Add a chat member",
      description =
          "Adds the specified user to the chat. The current user must have permission to add members.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Member successfully added."),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid UUID parameter or an operation that violates chat constraints.",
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
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "The current user cannot add members to this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
    {
  "message": "Not a member of this chat",
  "status": 403,
  "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat or user not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
    {
      "message": "User not found",
      "status": 404,
      "timestamp": "2026-12-16T15:30:00.516019951Z"
    }
  """))),
    @ApiResponse(
        responseCode = "409",
        description = "The user is already a member of the chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
    {
        "message": "User already in chat",
        "status": 409,
        "timestamp": "2026-12-16T15:30:00.516019951Z"
    }
  """)))
  })
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PostMapping("/{chatId}/members")
  public void addMember(
      @Parameter(description = "ID of the chat.", required = true) @PathVariable UUID chatId,
      @Parameter(description = "ID of the user to add.", required = true) @RequestParam UUID userId,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails currentUser) {

    chatService.addMember(new ChatId(chatId), new UserId(userId), currentUser.id());
  }

  @Operation(
      summary = "Remove a chat member",
      description = "Removes the specified user from the chat.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Member successfully removed."),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid operation or parameter",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Operation is not allowed for private chats",
    "status": 400,
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "The current user is not allowed to remove this member.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Only admins can do this",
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
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @DeleteMapping("/{chatId}/members/{userId}")
  public void removeMember(
      @Parameter(description = "ID of the chat.", required = true) @PathVariable UUID chatId,
      @Parameter(description = "ID of the member to remove.", required = true) @PathVariable
          UUID userId,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails currentUser) {

    chatService.removeMember(new ChatId(chatId), new UserId(userId), currentUser.id());
  }

  @Operation(
      summary = "Delete a chat",
      description =
          "Deletes the chat and its messages. The current user must have permission to delete the chat.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Chat successfully deleted."),
    @ApiResponse(
        responseCode = "400",
        description = "The chat ID is not a valid UUID.",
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
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "The current user cannot delete this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
      {
      "message": "Not a member of this chat",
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
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @DeleteMapping("/{chatId}")
  public void deleteChat(
      @Parameter(description = "ID of the chat.", required = true) @PathVariable UUID chatId,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails currentUser) {

    chatService.deleteChat(new ChatId(chatId), currentUser.id());
  }

  @Operation(
      summary = "Get chat members",
      description =
          "Returns all members of the chat. The authenticated user must be a member of the chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Chat members successfully retrieved.",
        content =
            @Content(array = @ArraySchema(schema = @Schema(implementation = ChatMemberDto.class)))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid chat ID format.",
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
        "timestamp": "2026-12-16T15:30:00.516019951Z"
    }
    """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "The user is not a member of this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Access denied",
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
  @GetMapping("/{chatId}/members")
  public List<ChatMemberDto> getMembers(
      @Parameter(description = "ID of the chat.", required = true) @PathVariable UUID chatId,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails currentUser) {

    List<ChatMemberResult> results = chatService.getMembers(new ChatId(chatId), currentUser.id());

    return results.stream().map(this::toDto).toList();
  }

  @Operation(
      summary = "Leave a chat",
      description = "Removes the authenticated user from the chat.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Successfully left the chat."),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid parameter or operation is not allowed for this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Operation is not allowed for private chats",
    "status": 400,
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "The administrator cannot leave the group.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Admin cannot leave chat",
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
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @DeleteMapping("/{chatId}/leave")
  public void leaveChat(
      @Parameter(description = "ID of the chat.", required = true) @PathVariable UUID chatId,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails currentUser) {

    chatService.leaveChat(new ChatId(chatId), currentUser.id());
  }

  @Operation(
      summary = "Rename a chat",
      description =
          "Changes the chat name. The current user must have permission to rename the chat.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Chat successfully renamed."),
    @ApiResponse(
        responseCode = "400",
        description = "Request validation failed or operation is not allowed.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
      {
        "message": "Field name: Chat name cannot be blank",
        "status": 400,
        "timestamp": "2026-12-16T15:30:00.516019951Z"
      }
      """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "The current user cannot rename this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Not a member of this chat",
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
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PatchMapping("/{chatId}/name")
  public void renameChat(
      @Parameter(description = "ID of the chat.", required = true) @PathVariable UUID chatId,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "New chat name.",
              required = true,
              content =
                  @Content(
                      schema = @Schema(implementation = RenameChatRequest.class),
                      examples =
                          @ExampleObject(value = """
{
"name": "Updated Project Team"
}
""")))
          @RequestBody
          @Valid
          RenameChatRequest request,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails currentUser) {

    RenameChatCommand command = new RenameChatCommand(request.name());

    chatService.renameChat(new ChatId(chatId), command, currentUser.id());
  }

  @Operation(
      summary = "Get a chat member profile",
      description =
          "Returns the profile of a chat member. "
              + "The authenticated user must be a member of the chat.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Member profile successfully retrieved.",
        content = @Content(schema = @Schema(implementation = UserProfileResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "The chat ID or user ID is not a valid UUID.",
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
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "The authenticated user is not a member of this chat.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "Not a member of this chat",
    "status": 403,
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }
  """))),
    @ApiResponse(
        responseCode = "404",
        description = "Chat or chat member not found.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
  {
    "message": "User is not a member of this chat",
    "status": 404,
    "timestamp": "2026-12-16T15:30:00.516019951Z"
  }

  """)))
  })
  @GetMapping("/{chatId}/members/{userId}/profile")
  public UserProfileResponse getMemberProfile(
      @Parameter(description = "ID of the chat.", required = true) @PathVariable UUID chatId,
      @Parameter(description = "ID of the member whose profile is requested.", required = true)
          @PathVariable
          UUID userId,
      @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails currentUser) {

    UserProfileResult result =
        chatService.getMemberProfile(new ChatId(chatId), currentUser.id(), new UserId(userId));

    return toProfileResponse(result);
  }

  private UserProfileResponse toProfileResponse(UserProfileResult result) {

    return new UserProfileResponse(result.id().value(), result.username(), result.handle());
  }

  private ChatDto toDto(ChatResult result) {

    List<ChatMemberDto> members =
        result.members() == null ? List.of() : result.members().stream().map(this::toDto).toList();

    return new ChatDto(
        result.id().value(),
        result.name(),
        result.type(),
        members,
        result.createdAt(),
        result.lastMessageAt(),
        toDto(result.lastMessage()),
        result.unreadCount(),
        result.lastMessageStatus());
  }

  private LastMessageDto toDto(LastMessageResult result) {

    if (result == null) {
      return null;
    }

    LastMessageAttachmentDto attachment =
        result.attachment() == null
            ? null
            : new LastMessageAttachmentDto(result.attachment().contentType());

    return new LastMessageDto(
        result.id().value(),
        new UserDto(
            result.sender().id().value(),
            result.sender().handle(),
            result.sender().username(),
            result.sender().role()),
        result.content(),
        result.createdAt(),
        attachment);
  }

  private ChatMemberDto toDto(ChatMemberResult result) {

    UUID lastReadMessageId =
        result.lastReadMessageId() == null ? null : result.lastReadMessageId().value();

    return new ChatMemberDto(
        new UserDto(
            result.user().id().value(),
            result.user().handle(),
            result.user().username(),
            result.user().role()),
        result.chatRole(),
        result.joinedAt(),
        lastReadMessageId);
  }

  private CursorPageResponse<ChatDto, CursorDto> toDto(
      CursorPageResult<ChatResult, ChatId> result) {

    List<ChatDto> content = result.content().stream().map(this::toDto).toList();

    CursorDto nextCursor =
        result.nextCursor() == null
            ? null
            : new CursorDto(result.nextCursor().time(), result.nextCursor().id().value());

    return new CursorPageResponse<>(content, nextCursor, result.hasNext());
  }
}
