package com.jeannimi.messenger.adapter.in.web.exception;

import com.jeannimi.messenger.adapter.out.filestorage.FileStorageException;
import com.jeannimi.messenger.application.exception.BadRequestException;
import com.jeannimi.messenger.application.exception.ChatNotFoundException;
import com.jeannimi.messenger.application.exception.ConflictException;
import com.jeannimi.messenger.application.exception.ForbiddenException;
import com.jeannimi.messenger.application.exception.NotFoundException;
import com.jeannimi.messenger.application.exception.UnauthorizedException;
import com.jeannimi.messenger.domain.exception.ChatException;
import com.jeannimi.messenger.domain.exception.MessageException;
import jakarta.validation.ConstraintViolationException;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  // =========================
  // 401 - Unauthorized
  // =========================

  @ExceptionHandler(UnauthorizedException.class)
  public ResponseEntity<ErrorResponse> handleUnauthorized(UnauthorizedException ex) {

    return buildResponse(ex.getMessage(), HttpStatus.UNAUTHORIZED);
  }

  // =========================
  // 400 - Bad Request
  // =========================

  @ExceptionHandler(BadRequestException.class)
  public ResponseEntity<ErrorResponse> handleBadRequest(BadRequestException ex) {

    return buildResponse(ex.getMessage(), HttpStatus.BAD_REQUEST);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ErrorResponse> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex) {

    Throwable cause = ex.getMostSpecificCause();
    String causeMessage = cause.getMessage();

    if (causeMessage != null && causeMessage.contains("ChatType")) {
      log.debug("Invalid chat type: {}", causeMessage);

      return buildResponse(
          "Invalid chat type. Allowed values: PRIVATE, GROUP", HttpStatus.BAD_REQUEST);
    }

    log.debug("Invalid request body: {}", causeMessage);

    return buildResponse("Invalid request body", HttpStatus.BAD_REQUEST);
  }

  // =========================
  // 403 - Forbidden
  // =========================

  @ExceptionHandler(ForbiddenException.class)
  public ResponseEntity<ErrorResponse> handleForbidden(ForbiddenException ex) {

    return buildResponse(ex.getMessage(), HttpStatus.FORBIDDEN);
  }

  // =========================
  // 404 - Not Found
  // =========================

  @ExceptionHandler(NotFoundException.class)
  public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException ex) {

    return buildResponse(ex.getMessage(), HttpStatus.NOT_FOUND);
  }

  @ExceptionHandler(ChatNotFoundException.class)
  public ResponseEntity<ErrorResponse> handleChatNotFound(ChatNotFoundException ex) {
    log.debug("Chat not found: {}", ex.getMessage());
    return buildResponse(ex.getMessage(), HttpStatus.NOT_FOUND);
  }

  // =========================
  // 409 - Conflict
  // =========================

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<ErrorResponse> handleConflict(ConflictException ex) {

    return buildResponse(ex.getMessage(), HttpStatus.CONFLICT);
  }

  // =========================
  // Validation (@Valid)
  // =========================

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {

    String message =
        ex.getBindingResult().getFieldErrors().stream()
            .map(err -> err.getField() + ": " + err.getDefaultMessage())
            .findFirst()
            .orElse("Method argument not valid, validation error");

    return buildResponse(message, HttpStatus.BAD_REQUEST);
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {

    String message =
        ex.getConstraintViolations().stream()
            .map(v -> v.getPropertyPath() + ": " + v.getMessage())
            .findFirst()
            .orElse("Constraint violation, validation error");

    return buildResponse(message, HttpStatus.BAD_REQUEST);
  }

  // =========================
  // Chat
  // =========================

  @ExceptionHandler(ChatException.class)
  public ResponseEntity<ErrorResponse> handleChat(ChatException ex) {

    HttpStatus status =
        switch (ex.getError()) {
          case NOT_CHAT_MEMBER, ONLY_ADMIN_ALLOWED, ADMIN_CANNOT_LEAVE -> HttpStatus.FORBIDDEN;

          case USER_ALREADY_IN_CHAT,
              LAST_ADMIN_CANNOT_BE_REMOVED,
              PRIVATE_CHAT_MUST_HAVE_TWO_MEMBERS,
              PRIVATE_CHAT_MUST_HAVE_PRIVATE_KEY -> HttpStatus.CONFLICT;

          case MEMBER_NOT_FOUND -> HttpStatus.NOT_FOUND;

          default -> HttpStatus.BAD_REQUEST;
        };

    return buildResponse(ex.getMessage(), status);
  }

  // =========================
  // Message
  // =========================

  @ExceptionHandler(MessageException.class)
  public ResponseEntity<ErrorResponse> handleMessage(MessageException ex) {

    HttpStatus status =
        switch (ex.getError()) {
          case CONTENT_BLANK,
              CONTENT_TOO_LONG,
              FILE_EMPTY,
              FILE_TOO_LARGE,
              FILE_NAME_INVALID,
              FILE_NAME_TOO_LONG,
              FILE_STORAGE_NAME_INVALID,
              FILE_STORAGE_NAME_TOO_LONG,
              FILE_CONTENT_TYPE_INVALID,
              FILE_CONTENT_TYPE_TOO_LONG,
              FILE_STORAGE_PATH_INVALID,
              FILE_STORAGE_PATH_TOO_LONG,
              CONTENT_NOT_ALLOWED -> HttpStatus.BAD_REQUEST;

          case FILE_STORAGE_FAILED -> HttpStatus.INTERNAL_SERVER_ERROR;
        };

    return buildResponse(ex.getMessage(), status);
  }

  // =========================
  // File storage
  // =========================

  @ExceptionHandler(FileStorageException.class)
  public ResponseEntity<ErrorResponse> handleFileStorage(FileStorageException ex) {

    log.error("File storage error", ex);

    return buildResponse("File storage error", HttpStatus.INTERNAL_SERVER_ERROR);
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceeded(
      MaxUploadSizeExceededException ex) {

    log.warn("File upload size exceeded: {}", ex.getMessage());

    return buildResponse(
        "File size exceeds the maximum allowed size", HttpStatus.CONTENT_TOO_LARGE);
  }

  // =========================
  // Fallback (500)
  // =========================

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleAll(Exception ex) {

    log.error("Unhandled exception", ex);

    return buildResponse("Internal server error", HttpStatus.INTERNAL_SERVER_ERROR);
  }

  // =========================
  // Helper
  // =========================

  private ResponseEntity<ErrorResponse> buildResponse(String message, HttpStatus status) {

    ErrorResponse error = new ErrorResponse(message, status.value(), LocalDateTime.now());

    return new ResponseEntity<>(error, status);
  }
}
