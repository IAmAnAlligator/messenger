package com.jeannimi.messenger.adapter.in.security.jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.adapter.in.security.CustomUserDetails;
import com.jeannimi.messenger.application.port.out.security.TokenServicePort;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

  private static final String ACCESS_TOKEN = "valid-access-token";
  private static final String REFRESH_TOKEN = "valid-refresh-token";
  private static final String ROLE = "USER";

  private static final UserId USER_ID =
      new UserId(UUID.fromString("01912345-6789-7abc-8def-0123456789ab"));

  @Mock private TokenServicePort tokenService;

  @Mock private JwtAuthenticationEntryPoint authenticationEntryPoint;

  private JwtAuthFilter filter;

  @BeforeEach
  void setUp() {
    filter = new JwtAuthFilter(tokenService, authenticationEntryPoint);
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void shouldContinueFilterChainWhenAuthorizationHeaderIsMissing() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    filter.doFilter(request, response, chain);

    assertNull(SecurityContextHolder.getContext().getAuthentication());
    assertTrue(chain.getRequest() != null);

    verifyNoInteractions(tokenService);
    verifyNoInteractions(authenticationEntryPoint);
  }

  @Test
  void shouldContinueFilterChainWhenAuthorizationHeaderDoesNotContainBearerToken()
      throws Exception {

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Basic credentials");

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    filter.doFilter(request, response, chain);

    assertTrue(chain.getRequest() != null);

    verifyNoInteractions(tokenService);
    verifyNoInteractions(authenticationEntryPoint);
  }

  @Test
  void shouldAuthenticateUserWhenAccessTokenIsValid() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    mockValidAccessToken();

    filter.doFilter(request, response, chain);

    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

    assertInstanceOf(UsernamePasswordAuthenticationToken.class, authentication);
    assertInstanceOf(CustomUserDetails.class, authentication.getPrincipal());

    CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();

    assertEquals(USER_ID, principal.id());
    assertTrue(
        authentication.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals("ROLE_USER")));

    assertInstanceOf(WebAuthenticationDetails.class, authentication.getDetails());
    assertTrue(chain.getRequest() != null);

    verify(tokenService).isTokenValid(ACCESS_TOKEN);
    verify(tokenService).extractTokenType(ACCESS_TOKEN);
    verify(tokenService).extractUserId(ACCESS_TOKEN);
    verify(tokenService).extractRole(ACCESS_TOKEN);

    verifyNoInteractions(authenticationEntryPoint);
  }

  @Test
  void shouldRejectInvalidToken() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    when(tokenService.isTokenValid(ACCESS_TOKEN)).thenReturn(false);

    filter.doFilter(request, response, chain);

    assertNull(SecurityContextHolder.getContext().getAuthentication());
    assertNull(chain.getRequest());

    verify(authenticationEntryPoint)
        .commence(
            eq(request),
            eq(response),
            argThat(
                exception ->
                    exception instanceof BadCredentialsException
                        && exception.getCause() instanceof JwtAuthenticationException));

    verify(tokenService).isTokenValid(ACCESS_TOKEN);
    verify(tokenService, never()).extractTokenType(anyString());
  }

  @Test
  void shouldRejectRefreshToken() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + REFRESH_TOKEN);

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    when(tokenService.isTokenValid(REFRESH_TOKEN)).thenReturn(true);
    when(tokenService.extractTokenType(REFRESH_TOKEN)).thenReturn("REFRESH");

    filter.doFilter(request, response, chain);

    assertNull(SecurityContextHolder.getContext().getAuthentication());
    assertNull(chain.getRequest());

    verify(authenticationEntryPoint)
        .commence(eq(request), eq(response), any(BadCredentialsException.class));

    verify(tokenService, never()).extractUserId(anyString());
  }

  @Test
  void shouldRejectTokenWithNullRole() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    when(tokenService.isTokenValid(ACCESS_TOKEN)).thenReturn(true);
    when(tokenService.extractTokenType(ACCESS_TOKEN)).thenReturn("ACCESS");
    when(tokenService.extractUserId(ACCESS_TOKEN)).thenReturn(USER_ID);
    when(tokenService.extractRole(ACCESS_TOKEN)).thenReturn(null);

    filter.doFilter(request, response, chain);

    assertNull(SecurityContextHolder.getContext().getAuthentication());
    assertNull(chain.getRequest());

    verify(authenticationEntryPoint)
        .commence(eq(request), eq(response), any(BadCredentialsException.class));
  }

  @Test
  void shouldRejectTokenWithBlankRole() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    when(tokenService.isTokenValid(ACCESS_TOKEN)).thenReturn(true);
    when(tokenService.extractTokenType(ACCESS_TOKEN)).thenReturn("ACCESS");
    when(tokenService.extractUserId(ACCESS_TOKEN)).thenReturn(USER_ID);
    when(tokenService.extractRole(ACCESS_TOKEN)).thenReturn("   ");

    filter.doFilter(request, response, chain);

    assertNull(SecurityContextHolder.getContext().getAuthentication());
    assertNull(chain.getRequest());

    verify(authenticationEntryPoint)
        .commence(eq(request), eq(response), any(BadCredentialsException.class));
  }

  @Test
  void shouldRejectEmptyBearerToken() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer ");

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    filter.doFilter(request, response, chain);

    assertNull(SecurityContextHolder.getContext().getAuthentication());
    assertNull(chain.getRequest());

    verify(authenticationEntryPoint)
        .commence(eq(request), eq(response), any(BadCredentialsException.class));

    verifyNoInteractions(tokenService);
  }

  @Test
  void shouldSkipFilterForRefreshEndpoint() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setServletPath("/api/auth/refresh");

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    filter.doFilter(request, response, chain);

    assertTrue(chain.getRequest() != null);

    verifyNoInteractions(tokenService);
    verifyNoInteractions(authenticationEntryPoint);
  }

  @Test
  void shouldSkipTokenValidationWhenAuthenticationAlreadyExists() throws Exception {
    Authentication existingAuthentication = new UsernamePasswordAuthenticationToken("user", null);

    SecurityContextHolder.getContext().setAuthentication(existingAuthentication);

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + ACCESS_TOKEN);

    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    filter.doFilter(request, response, chain);

    assertEquals(existingAuthentication, SecurityContextHolder.getContext().getAuthentication());

    assertTrue(chain.getRequest() != null);

    verifyNoInteractions(tokenService);
    verifyNoInteractions(authenticationEntryPoint);
  }

  private void mockValidAccessToken() {
    when(tokenService.isTokenValid(ACCESS_TOKEN)).thenReturn(true);
    when(tokenService.extractTokenType(ACCESS_TOKEN)).thenReturn("ACCESS");
    when(tokenService.extractUserId(ACCESS_TOKEN)).thenReturn(USER_ID);
    when(tokenService.extractRole(ACCESS_TOKEN)).thenReturn(ROLE);
  }
}
