package com.jeannimi.messenger.adapter.in.security.jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

class JwtAccessDeniedHandlerTest {

  private JwtAccessDeniedHandler handler;

  @BeforeEach
  void setUp() {
    handler = new JwtAccessDeniedHandler();
  }

  @Test
  void shouldReturnForbiddenStatusAndJsonResponse() throws ServletException, IOException {
    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();

    AccessDeniedException exception = new AccessDeniedException("Insufficient permissions");

    handler.handle(request, response, exception);

    assertEquals(403, response.getStatus());
    assertTrue(response.getContentType().startsWith("application/json"));
    assertEquals("UTF-8", response.getCharacterEncoding());

    String body = response.getContentAsString();

    assertTrue(body.contains("\"status\": 403"));
    assertTrue(body.contains("\"error\": \"Forbidden\""));
    assertTrue(body.contains("\"message\": \"Access denied\""));
  }

  @Test
  void shouldNotExposeOriginalExceptionMessage() throws ServletException, IOException {
    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();

    AccessDeniedException exception = new AccessDeniedException("Sensitive internal information");

    handler.handle(request, response, exception);

    String body = response.getContentAsString();

    assertTrue(body.contains("\"message\": \"Access denied\""));
    assertTrue(!body.contains("Sensitive internal information"));
  }

  @Test
  void shouldThrowNullPointerExceptionWhenRequestIsNull() {
    MockHttpServletResponse response = new MockHttpServletResponse();
    AccessDeniedException exception = new AccessDeniedException("Insufficient permissions");

    NullPointerException thrown =
        assertThrows(NullPointerException.class, () -> handler.handle(null, response, exception));

    assertEquals("request", thrown.getMessage());
  }

  @Test
  void shouldThrowNullPointerExceptionWhenResponseIsNull() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    AccessDeniedException exception = new AccessDeniedException("Insufficient permissions");

    NullPointerException thrown =
        assertThrows(NullPointerException.class, () -> handler.handle(request, null, exception));

    assertEquals("response", thrown.getMessage());
  }

  @Test
  void shouldThrowNullPointerExceptionWhenExceptionIsNull() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();

    NullPointerException thrown =
        assertThrows(NullPointerException.class, () -> handler.handle(request, response, null));

    assertEquals("exception", thrown.getMessage());
  }
}
