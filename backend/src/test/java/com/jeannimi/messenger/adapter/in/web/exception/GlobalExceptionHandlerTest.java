package com.jeannimi.messenger.adapter.in.web.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.filestorage.FileStorageException;
import com.jeannimi.messenger.application.exception.BadRequestException;
import com.jeannimi.messenger.application.exception.ChatNotFoundException;
import com.jeannimi.messenger.application.exception.ConflictException;
import com.jeannimi.messenger.application.exception.ForbiddenException;
import com.jeannimi.messenger.application.exception.NotFoundException;
import com.jeannimi.messenger.application.exception.UnauthorizedException;
import com.jeannimi.messenger.domain.exception.ChatError;
import com.jeannimi.messenger.domain.exception.ChatException;
import com.jeannimi.messenger.domain.exception.MessageError;
import com.jeannimi.messenger.domain.exception.MessageException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalExceptionHandlerTest {

  private GlobalExceptionHandler handler;

  @BeforeEach
  void setUp() {
    handler = new GlobalExceptionHandler();
  }

  @Test
  void shouldHandleUnauthorizedException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleUnauthorized(new UnauthorizedException("Unauthorized"));

    assertResponse(response, HttpStatus.UNAUTHORIZED, "Unauthorized");
  }

  @Test
  void shouldHandleBadRequestException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleBadRequest(new BadRequestException("Invalid request"));

    assertResponse(response, HttpStatus.BAD_REQUEST, "Invalid request");
  }

  @Test
  void shouldHandleForbiddenException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleForbidden(new ForbiddenException("Access denied"));

    assertResponse(response, HttpStatus.FORBIDDEN, "Access denied");
  }

  @Test
  void shouldHandleNotFoundException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleNotFound(new NotFoundException("Resource not found"));

    assertResponse(response, HttpStatus.NOT_FOUND, "Resource not found");
  }

  @Test
  void shouldHandleChatNotFoundException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleChatNotFound(new ChatNotFoundException("Chat not found"));

    assertResponse(response, HttpStatus.NOT_FOUND, "Chat not found");
  }

  @Test
  void shouldHandleConflictException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleConflict(new ConflictException("Resource already exists"));

    assertResponse(response, HttpStatus.CONFLICT, "Resource already exists");
  }

  @Test
  void shouldHandleHttpMessageNotReadableForInvalidChatType() {
    HttpMessageNotReadableException exception =
        new HttpMessageNotReadableException(
            "Invalid request body",
            new IllegalArgumentException("Cannot deserialize ChatType"),
            mock(HttpInputMessage.class));

    ResponseEntity<ErrorResponse> response = handler.handleHttpMessageNotReadable(exception);

    assertResponse(
        response, HttpStatus.BAD_REQUEST, "Invalid chat type. Allowed values: PRIVATE, GROUP");
  }

  @Test
  void shouldHandleHttpMessageNotReadableForInvalidRequestBody() {
    HttpMessageNotReadableException exception =
        new HttpMessageNotReadableException(
            "Invalid request body",
            new IllegalArgumentException("Unexpected character"),
            mock(HttpInputMessage.class));

    ResponseEntity<ErrorResponse> response = handler.handleHttpMessageNotReadable(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "Invalid request body");
  }

  @Test
  void shouldHandleHttpMessageNotReadableWhenCauseMessageIsNull() {
    HttpMessageNotReadableException exception =
        new HttpMessageNotReadableException(
            "Invalid request body",
            new RuntimeException((String) null),
            mock(HttpInputMessage.class));

    ResponseEntity<ErrorResponse> response = handler.handleHttpMessageNotReadable(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "Invalid request body");
  }

  @Test
  void shouldHandleValidationException() {
    BindingResult bindingResult = mock(BindingResult.class);

    MethodArgumentNotValidException exception = mock(MethodArgumentNotValidException.class);

    when(exception.getBindingResult()).thenReturn(bindingResult);
    when(bindingResult.getFieldErrors())
        .thenReturn(java.util.List.of(new FieldError("request", "username", "must not be blank")));

    ResponseEntity<ErrorResponse> response = handler.handleValidation(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "Field username: must not be blank");
  }

  @Test
  void shouldHandleValidationExceptionWithoutFieldErrors() {
    BindingResult bindingResult = mock(BindingResult.class);

    MethodArgumentNotValidException exception = mock(MethodArgumentNotValidException.class);

    when(exception.getBindingResult()).thenReturn(bindingResult);
    when(bindingResult.getFieldErrors()).thenReturn(java.util.List.of());

    ResponseEntity<ErrorResponse> response = handler.handleValidation(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "Method argument not valid, validation error");
  }

  @Test
  void shouldHandleConstraintViolationException() {
    ConstraintViolation<?> violation = mock(ConstraintViolation.class);
    Path propertyPath = mock(Path.class);

    when(violation.getPropertyPath()).thenReturn(propertyPath);
    when(propertyPath.toString()).thenReturn("update.username");
    when(violation.getMessage()).thenReturn("must not be blank");

    ConstraintViolationException exception = new ConstraintViolationException(Set.of(violation));

    ResponseEntity<ErrorResponse> response = handler.handleConstraintViolation(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "update.username: must not be blank");
  }

  @Test
  void shouldHandleConstraintViolationExceptionWithoutViolations() {
    ConstraintViolationException exception = new ConstraintViolationException(Set.of());

    ResponseEntity<ErrorResponse> response = handler.handleConstraintViolation(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "Constraint violation, validation error");
  }

  @Test
  void shouldHandleChatExceptionAsForbidden() {
    assertChatError(ChatError.NOT_CHAT_MEMBER, HttpStatus.FORBIDDEN);

    assertChatError(ChatError.ONLY_ADMIN_ALLOWED, HttpStatus.FORBIDDEN);

    assertChatError(ChatError.ADMIN_CANNOT_LEAVE, HttpStatus.FORBIDDEN);
  }

  @Test
  void shouldHandleChatExceptionAsConflict() {
    assertChatError(ChatError.USER_ALREADY_IN_CHAT, HttpStatus.CONFLICT);

    assertChatError(ChatError.LAST_ADMIN_CANNOT_BE_REMOVED, HttpStatus.CONFLICT);

    assertChatError(ChatError.PRIVATE_CHAT_MUST_HAVE_TWO_MEMBERS, HttpStatus.CONFLICT);

    assertChatError(ChatError.PRIVATE_CHAT_MUST_HAVE_PRIVATE_KEY, HttpStatus.CONFLICT);
  }

  @Test
  void shouldHandleChatExceptionAsNotFound() {
    assertChatError(ChatError.MEMBER_NOT_FOUND, HttpStatus.NOT_FOUND);
  }

  @Test
  void shouldHandleChatExceptionAsBadRequest() {
    assertChatError(ChatError.CHAT_NAME_EMPTY, HttpStatus.BAD_REQUEST);
  }

  @Test
  void shouldHandleMessageExceptionAsBadRequest() {
    for (MessageError error :
        new MessageError[] {
          MessageError.CONTENT_BLANK,
          MessageError.CONTENT_TOO_LONG,
          MessageError.FILE_EMPTY,
          MessageError.FILE_TOO_LARGE,
          MessageError.FILE_NAME_INVALID,
          MessageError.FILE_NAME_TOO_LONG,
          MessageError.FILE_STORAGE_NAME_INVALID,
          MessageError.FILE_STORAGE_NAME_TOO_LONG,
          MessageError.FILE_CONTENT_TYPE_INVALID,
          MessageError.FILE_CONTENT_TYPE_TOO_LONG,
          MessageError.FILE_STORAGE_PATH_INVALID,
          MessageError.FILE_STORAGE_PATH_TOO_LONG,
          MessageError.CONTENT_NOT_ALLOWED
        }) {

      assertMessageError(error, HttpStatus.BAD_REQUEST);
    }
  }

  @Test
  void shouldHandleMessageExceptionAsInternalServerError() {
    assertMessageError(MessageError.FILE_STORAGE_FAILED, HttpStatus.INTERNAL_SERVER_ERROR);
  }

  @Test
  void shouldHandleFileStorageException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleFileStorage(new FileStorageException("Disk unavailable"));

    assertResponse(response, HttpStatus.INTERNAL_SERVER_ERROR, "File storage error");
  }

  @Test
  void shouldHandleMaxUploadSizeExceededException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleMaxUploadSizeExceeded(new MaxUploadSizeExceededException(10_000L));

    assertResponse(
        response, HttpStatus.CONTENT_TOO_LARGE, "File size exceeds the maximum allowed size");
  }

  @Test
  void shouldHandleUnexpectedException() {
    ResponseEntity<ErrorResponse> response =
        handler.handleAll(new RuntimeException("Unexpected error"));

    assertResponse(response, HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
  }

  @Test
  void shouldHandleMethodArgumentTypeMismatchForUuid() {
    MethodArgumentTypeMismatchException exception = mock(MethodArgumentTypeMismatchException.class);

    doReturn(UUID.class).when(exception).getRequiredType();
    when(exception.getName()).thenReturn("chatId");

    ResponseEntity<ErrorResponse> response = handler.handleMethodArgumentTypeMismatch(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "Invalid UUID format for parameter: chatId");
  }

  @Test
  void shouldHandleMethodArgumentTypeMismatchForNonUuid() {
    MethodArgumentTypeMismatchException exception = mock(MethodArgumentTypeMismatchException.class);

    doReturn(Long.class).when(exception).getRequiredType();
    when(exception.getName()).thenReturn("page");

    ResponseEntity<ErrorResponse> response = handler.handleMethodArgumentTypeMismatch(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "Invalid value for parameter: page");
  }

  @Test
  void shouldHandleMissingServletRequestPartException() {
    MissingServletRequestPartException exception = new MissingServletRequestPartException("file");

    ResponseEntity<ErrorResponse> response = handler.handleMissingServletRequestPart(exception);

    assertResponse(response, HttpStatus.BAD_REQUEST, "Required request part 'file' is missing");
  }

  @Test
  void shouldHandleMissingServletRequestParameterException() {
    MissingServletRequestParameterException exception =
        new MissingServletRequestParameterException("chatId", "UUID");

    ResponseEntity<ErrorResponse> response =
        handler.handleMissingServletRequestParameter(exception);

    assertResponse(
        response, HttpStatus.BAD_REQUEST, "Required request parameter 'chatId' is missing");
  }

  @Test
  void shouldHandleNoResourceFoundException() {
    NoResourceFoundException exception =
        new NoResourceFoundException(HttpMethod.GET, "api/unknown", "");

    ResponseEntity<ErrorResponse> response = handler.handleNoResourceFound(exception);

    assertResponse(response, HttpStatus.NOT_FOUND, exception.getMessage());
  }

  private void assertChatError(ChatError error, HttpStatus expectedStatus) {
    ChatException exception = new ChatException(error, "Chat error");

    ResponseEntity<ErrorResponse> response = handler.handleChat(exception);

    assertResponse(response, expectedStatus, "Chat error");
  }

  private void assertMessageError(MessageError error, HttpStatus expectedStatus) {

    MessageException exception = new MessageException(error, "Message error");

    ResponseEntity<ErrorResponse> response = handler.handleMessage(exception);

    assertResponse(response, expectedStatus, "Message error");
  }

  private void assertResponse(
      ResponseEntity<ErrorResponse> response, HttpStatus expectedStatus, String expectedMessage) {

    assertThat(response.getStatusCode()).isEqualTo(expectedStatus);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().getMessage()).isEqualTo(expectedMessage);
    assertThat(response.getBody().getStatus()).isEqualTo(expectedStatus.value());
    assertThat(response.getBody().getTimestamp()).isNotNull();
    assertThat(response.getBody().getTimestamp()).isBeforeOrEqualTo(Instant.now());
  }
}
