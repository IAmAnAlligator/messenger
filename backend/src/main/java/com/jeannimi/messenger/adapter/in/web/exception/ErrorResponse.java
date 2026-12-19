package com.jeannimi.messenger.adapter.in.web.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Standard API error response")
public class ErrorResponse {

  @Schema(
      description = "Human-readable error description",
      example = "Full authentication is required to access this resource",
      requiredMode = Schema.RequiredMode.REQUIRED)
  private String message;

  @Schema(
      description = "HTTP status code",
      example = "401",
      requiredMode = Schema.RequiredMode.REQUIRED)
  private int status;

  @Schema(
      description = "Date and time when the error occurred",
      example = "2026-12-16T15:30:00.516019951Z",
      type = "string",
      format = "date-time",
      requiredMode = Schema.RequiredMode.REQUIRED)
  private Instant timestamp;
}
