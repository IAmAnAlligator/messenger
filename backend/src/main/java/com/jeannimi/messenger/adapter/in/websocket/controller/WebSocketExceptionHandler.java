package com.jeannimi.messenger.adapter.in.websocket.controller;

import com.jeannimi.messenger.adapter.in.websocket.dto.WebSocketErrorResponse;
import com.jeannimi.messenger.application.exception.ForbiddenException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.support.MethodArgumentNotValidException;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.web.bind.annotation.ControllerAdvice;

@Slf4j
@ControllerAdvice
public class WebSocketExceptionHandler {

  @MessageExceptionHandler(MethodArgumentNotValidException.class)
  @SendToUser("/queue/errors")
  public WebSocketErrorResponse handleValidation(MethodArgumentNotValidException ex) {

    String message =
        ex.getBindingResult() == null
            ? "Validation error"
            : ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(DefaultMessageSourceResolvable::getDefaultMessage)
                .orElse("Validation error");

    log.error("WebSocket validation error: {}", ex.getMessage(), ex);

    return new WebSocketErrorResponse(message);
  }

  @MessageExceptionHandler(ForbiddenException.class)
  @SendToUser("/queue/errors")
  public WebSocketErrorResponse handleForbidden(ForbiddenException ex) {

    log.error("WebSocket forbidden error: {}", ex.getMessage(), ex);

    return new WebSocketErrorResponse(ex.getMessage());
  }
}
