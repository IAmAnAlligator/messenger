package com.jeannimi.messenger.adapter.in.web.notification;

import com.jeannimi.messenger.adapter.in.security.CustomUserDetails;
import com.jeannimi.messenger.adapter.in.web.exception.ErrorResponse;
import com.jeannimi.messenger.adapter.in.web.notification.dto.WebPushSubscriptionRequest;
import com.jeannimi.messenger.adapter.in.web.notification.dto.WebPushSubscriptionResponse;
import com.jeannimi.messenger.application.notification.dto.WebPushSubscriptionResult;
import com.jeannimi.messenger.application.port.in.WebPushSubscriptionUseCase;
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
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications/push/subscriptions")
@RequiredArgsConstructor
@Validated
@Tag(
    name = "Notifications",
    description = "Notification preferences and Web Push subscription management.")
public class WebPushSubscriptionController {

  private final WebPushSubscriptionUseCase webPushSubscriptionUseCase;

  @Operation(
      summary = "Register a Web Push subscription",
      description =
          """
            Registers a Web Push subscription for the authenticated user.
            The subscription contains an endpoint and encryption keys required
            to deliver push notifications to the user's browser.
            """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Web Push subscription registered successfully.",
        content = @Content(schema = @Schema(implementation = WebPushSubscriptionResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid subscription request.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
            {
            	"message": "Field p256dh: must not be blank",
            	"status": 400,
            	"timestamp": "2026-12-16T15:30:00.516019951Z"
            }
            """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  @ResponseStatus(HttpStatus.CREATED)
  @PostMapping
  public WebPushSubscriptionResponse register(
      @AuthenticationPrincipal CustomUserDetails user,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Web Push subscription details.",
              required = true,
              content =
                  @Content(schema = @Schema(implementation = WebPushSubscriptionRequest.class)))
          @Valid
          @RequestBody
          WebPushSubscriptionRequest request) {

    WebPushSubscriptionResult result =
        webPushSubscriptionUseCase.register(
            user.id(), request.endpoint(), request.p256dh(), request.auth());

    return toResponse(result);
  }

  @Operation(
      summary = "Get Web Push subscriptions",
      description = "Returns all Web Push subscriptions registered by the authenticated user.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Web Push subscriptions retrieved successfully.",
        content =
            @Content(
                array =
                    @ArraySchema(
                        schema = @Schema(implementation = WebPushSubscriptionResponse.class)))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  @GetMapping
  public List<WebPushSubscriptionResponse> getSubscriptions(
      @AuthenticationPrincipal CustomUserDetails user) {

    return webPushSubscriptionUseCase.getSubscriptions(user.id()).stream()
        .map(this::toResponse)
        .toList();
  }

  @Operation(
      summary = "Delete a Web Push subscription",
      description =
          "Deletes the specified Web Push subscription belonging to the authenticated user.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Web Push subscription deleted successfully."),
    @ApiResponse(
        responseCode = "400",
        description = "Endpoint parameter is missing or blank.",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
            {
            	"message": "Required request parameter 'endpoint' is missing",
            	"status": 400,
            	"timestamp": "2026-12-16T15:30:00.516019951Z"
            }
            """))),
    @ApiResponse(
        responseCode = "401",
        description = "Authentication required.",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @DeleteMapping
  public void delete(
      @AuthenticationPrincipal CustomUserDetails user,
      @Parameter(
              description = "Endpoint URL of the Web Push subscription to delete.",
              required = true,
              example = "https://example.push.service/send/123456")
          @RequestParam
          @NotBlank
          String endpoint) {

    webPushSubscriptionUseCase.delete(user.id(), endpoint);
  }

  private WebPushSubscriptionResponse toResponse(WebPushSubscriptionResult result) {
    return new WebPushSubscriptionResponse(
        result.id(), result.endpoint(), result.createdAt(), result.lastUsedAt());
  }
}
