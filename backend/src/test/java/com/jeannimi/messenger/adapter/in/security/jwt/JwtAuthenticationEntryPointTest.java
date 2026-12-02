package com.jeannimi.messenger.adapter.in.security.jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jeannimi.messenger.adapter.in.web.exception.ErrorResponse;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import tools.jackson.databind.ObjectMapper;

class JwtAuthenticationEntryPointTest {

  private JwtAuthenticationEntryPoint entryPoint;
  private ObjectMapper objectMapper;

  @BeforeEach
  void setUp() {
    objectMapper = new ObjectMapper();
    entryPoint = new JwtAuthenticationEntryPoint(objectMapper);
  }

  @Test
  void shouldReturnUnauthorizedResponse() throws ServletException, IOException {
    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();

    BadCredentialsException exception = new BadCredentialsException("Invalid or expired token");

    entryPoint.commence(request, response, exception);

    assertEquals(401, response.getStatus());
    assertEquals("application/json;charset=UTF-8", response.getContentType());

    ErrorResponse error =
        objectMapper.readValue(response.getContentAsString(), ErrorResponse.class);

    assertEquals("Invalid or expired token", error.getMessage());
    assertEquals(401, error.getStatus());
    assertNotNull(error.getTimestamp());
  }

  @Test
  void shouldIncludeExceptionMessageInResponse() throws ServletException, IOException {
    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();

    BadCredentialsException exception = new BadCredentialsException("Authentication required");

    entryPoint.commence(request, response, exception);

    String body = response.getContentAsString();

    assertTrue(body.contains("Authentication required"));
  }
}
