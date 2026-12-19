package com.jeannimi.messenger.adapter.in.web.message;

import com.jeannimi.messenger.adapter.in.security.CustomUserDetails;
import com.jeannimi.messenger.adapter.in.web.exception.ErrorResponse;
import com.jeannimi.messenger.adapter.in.web.message.dto.MessageDto;
import com.jeannimi.messenger.adapter.in.web.message.dto.MessageSendRequest;
import com.jeannimi.messenger.adapter.in.web.message.mapper.FileUploadMapper;
import com.jeannimi.messenger.application.message.dto.MessageResult;
import com.jeannimi.messenger.application.message.service.PrivateMessageService;
import com.jeannimi.messenger.domain.user.UserId;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/private-messages")
@RequiredArgsConstructor
@Tag(
    name = "Messages",
    description = "Chat message operations, including file uploads and downloads.")
public class PrivateMessageController {

  private final PrivateMessageService privateMessageService;
  private final FileUploadMapper fileUploadMapper;

  @Operation(
      summary = "Send a private text message",
      description =
          """
          Sends a text message to another user.
          A private chat is used or created for the sender and recipient.
          """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Private message created successfully.",
        content = @Content(schema = @Schema(implementation = MessageDto.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid recipient UUID or invalid message request.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "Invalid recipient UUID",
                      value =
                          """
                      {
                        "message": "Invalid UUID format for parameter: recipientUserId",
                        "status": 400,
                        "timestamp": "2026-12-19T12:10:14.073861926Z"
                      }
                      """),
                  @ExampleObject(
                      name = "Invalid message request",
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
        responseCode = "404",
        description = "Recipient user not found.",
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
                """)))
  })
  @ResponseStatus(HttpStatus.CREATED)
  @PostMapping("/{recipientUserId}")
  public MessageDto sendMessage(
      @Parameter(description = "ID of the message recipient.", required = true) @PathVariable
          UUID recipientUserId,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Message content.",
              required = true,
              content = @Content(schema = @Schema(implementation = MessageSendRequest.class)))
          @RequestBody
          @Valid
          MessageSendRequest request,
      @AuthenticationPrincipal CustomUserDetails user) {
    MessageResult result =
        privateMessageService.sendMessage(
            user.id(), new UserId(recipientUserId), request.content());

    return MessageDto.fromResult(result);
  }

  @Operation(
      summary = "Send a private file message",
      description = "Uploads a file and sends it to another user as a private message.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "File uploaded and private message created.",
        content =
            @Content(
                schema = @Schema(implementation = MessageDto.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {
                  "id": "01a28e46-ed79-7d44-9c8d-95042e799494",
                  "chatId": "01a28e41-29b8-79eb-89b9-d5703c02c395",
                  "sender": {
                    "id": "01a21883-f528-7678-91e4-0ea6013f7558",
                    "handle": "7ewngp0",
                    "username": "Alex",
                    "role": "USER"
                  },
                  "content": null,
                  "createdAt": "2026-12-16T15:30:00.516019951Z",
                  "attachment": {
                    "id": "01a28e46-ed79-7b0b-9c8c-9958678a2446",
                    "originalFileName": "Screenshot_20261212_145356.png",
                    "contentType": "image/png",
                    "size": 751623,
                    "url": "/api/chats/01a28e41-29b8-79eb-89b9-d5703c02c395/messages/01a28e46-ed79-7d44-9c8d-95042e799494/file"
                  }
                }
                """))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid recipient UUID or invalid file request.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "Invalid recipient UUID",
                      value =
                          """
                      {
                        "message": "Invalid UUID format for parameter: recipientUserId",
                        "status": 400,
                        "timestamp": "2026-12-19T12:10:14.073861926Z"
                      }
                      """),
                  @ExampleObject(
                      name = "Invalid file request",
                      value =
                          """
                      {
                        "message": "File is required",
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
        responseCode = "404",
        description = "Recipient user not found.",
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
        responseCode = "413",
        description = "Uploaded file exceeds the maximum allowed size.",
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
  @PostMapping("/{recipientUserId}/file")
  public MessageDto sendFile(
      @Parameter(description = "ID of the message recipient.", required = true) @PathVariable
          UUID recipientUserId,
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
        privateMessageService.sendFile(
            user.id(), new UserId(recipientUserId), fileUploadMapper.toFileUploadCommand(file));

    return MessageDto.fromResult(result);
  }
}
