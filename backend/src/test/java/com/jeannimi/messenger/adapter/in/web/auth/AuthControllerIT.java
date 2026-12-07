package com.jeannimi.messenger.adapter.in.web.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.support.TestStorage;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=false",
      "file-storage.cleanup.enabled=false",
      "spring.mail.host=localhost",
      "spring.mail.port=1025",
      "spring.mail.username=test",
      "spring.mail.password=test",
      "app.mail.from=test@example.com",
      "app.frontend-url=http://localhost:5173",
      "app.auth.cookie.secure=false",
      "security.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "security.access-expiration=900000",
      "security.refresh-expiration=2592000000",
      "encryption.messages.active-key-id=1",
      "encryption.messages.keys.1=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "encryption.files.active-key-id=1",
      "encryption.files.keys.1=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "app.web-push.enabled=false",
      "app.notification.outbox.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@AutoConfigureMockMvc
// @DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AuthControllerIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(AuthControllerIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String LOGIN_URL = "/api/auth/login";
  private static final String REFRESH_URL = "/api/auth/refresh";
  private static final String LOGOUT_URL = "/api/auth/logout";

  private static final String REFRESH_COOKIE = "refreshToken";

  private static final String EMAIL = "test@example.com";
  private static final String PASSWORD = "password123";
  private static final String USERNAME = "Test User";

  @Autowired private MockMvc mockMvc;

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_auth_controller_it");

    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(AuthControllerIT.class);
  }

  @Test
  void registerShouldReturnCreatedAndSetRefreshCookie() throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(REGISTER_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(registerRequest(EMAIL)))
            .andExpect(status().isCreated())
            .andReturn();

    String accessToken = extractAccessToken(result);
    String refreshToken = extractRefreshToken(result);

    assertThat(accessToken).isNotBlank();
    assertThat(refreshToken).isNotBlank();

    String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);

    assertThat(setCookie)
        .contains("HttpOnly")
        .contains("Path=/")
        .contains("SameSite=Lax")
        .contains("Max-Age=2592000");

    assertThat(refreshTokenExists(refreshToken)).isTrue();

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE LOWER(email) = LOWER(?)", Integer.class, EMAIL))
        .isEqualTo(1);
  }

  @Test
  void registerShouldReturnConflictWhenEmailAlreadyExists() throws Exception {
    registerUser(EMAIL);

    mockMvc
        .perform(
            post(REGISTER_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerRequest(EMAIL)))
        .andExpect(status().isConflict());

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE LOWER(email) = LOWER(?)", Integer.class, EMAIL))
        .isEqualTo(1);
  }

  @Test
  void registerShouldReturnBadRequestWhenRequestIsInvalid() throws Exception {
    mockMvc
        .perform(
            post(REGISTER_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "username": "",
                      "email": "invalid-email",
                      "password": "123"
                    }
                    """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void loginShouldReturnAccessTokenAndRefreshCookie() throws Exception {
    registerUser(EMAIL);

    MvcResult result =
        mockMvc
            .perform(
                post(LOGIN_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginRequest(EMAIL, PASSWORD)))
            .andExpect(status().isOk())
            .andReturn();

    assertThat(extractAccessToken(result)).isNotBlank();
    assertThat(extractRefreshToken(result)).isNotBlank();
  }

  @Test
  void loginShouldReturnUnauthorizedWhenPasswordIsIncorrect() throws Exception {
    registerUser(EMAIL);

    mockMvc
        .perform(
            post(LOGIN_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginRequest(EMAIL, "wrong-password")))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void loginShouldReturnUnauthorizedWhenUserDoesNotExist() throws Exception {
    mockMvc
        .perform(
            post(LOGIN_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginRequest(EMAIL, PASSWORD)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void accessTokenShouldAuthorizeProtectedEndpoint() throws Exception {
    MvcResult registrationResult = registerUser(EMAIL);

    String accessToken = extractAccessToken(registrationResult);

    mockMvc
        .perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isOk());
  }

  @Test
  void protectedEndpointShouldReturnUnauthorizedWithoutAccessToken() throws Exception {
    mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
  }

  @Test
  void protectedEndpointShouldReturnUnauthorizedWithMalformedAccessToken() throws Exception {
    mockMvc
        .perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void refreshShouldRotateRefreshToken() throws Exception {
    MvcResult registrationResult = registerUser(EMAIL);

    String oldRefreshToken = extractRefreshToken(registrationResult);

    MvcResult refreshResult =
        mockMvc
            .perform(post(REFRESH_URL).cookie(refreshCookie(oldRefreshToken)))
            .andExpect(status().isOk())
            .andReturn();

    String newRefreshToken = extractRefreshToken(refreshResult);

    assertThat(newRefreshToken).isNotBlank().isNotEqualTo(oldRefreshToken);
    assertThat(extractAccessToken(refreshResult)).isNotBlank();

    String oldTokenHash = hashToken(oldRefreshToken);
    String newTokenHash = hashToken(newRefreshToken);

    assertThat(getTokenRevokedAt(oldTokenHash)).isNotNull();
    assertThat(getTokenReplacedBy(oldTokenHash)).isNotNull();

    assertThat(refreshTokenExists(newRefreshToken)).isTrue();

    assertThat(
            jdbcTemplate.queryForObject(
                """
            SELECT COUNT(*)
            FROM refresh_tokens
            WHERE token_hash = ?
              AND revoked_at IS NULL
            """,
                Integer.class,
                newTokenHash))
        .isEqualTo(1);
  }

  @Test
  void refreshShouldRevokeSessionWhenOldRefreshTokenIsReused() throws Exception {
    MvcResult registrationResult = registerUser(EMAIL);

    String oldRefreshToken = extractRefreshToken(registrationResult);

    MvcResult refreshResult =
        mockMvc
            .perform(post(REFRESH_URL).cookie(refreshCookie(oldRefreshToken)))
            .andExpect(status().isOk())
            .andReturn();

    String newRefreshToken = extractRefreshToken(refreshResult);

    String oldTokenHash = hashToken(oldRefreshToken);

    UUID sessionId =
        jdbcTemplate.queryForObject(
            "SELECT session_id FROM refresh_tokens WHERE token_hash = ?", UUID.class, oldTokenHash);

    // Повторно отправляем уже использованный refresh token.
    mockMvc
        .perform(post(REFRESH_URL).cookie(refreshCookie(oldRefreshToken)))
        .andExpect(status().isUnauthorized());

    // При обнаружении повторного использования отзываются все активные токены сессии.
    assertThat(
            jdbcTemplate.queryForObject(
                """
            SELECT COUNT(*)
            FROM refresh_tokens
            WHERE session_id = ?
              AND revoked_at IS NULL
            """,
                Integer.class,
                sessionId))
        .isZero();

    assertThat(getTokenRevokedAt(hashToken(newRefreshToken))).isNotNull();
  }

  @Test
  void refreshShouldReturnUnauthorizedWhenTokenIsExpiredInDatabase() throws Exception {
    MvcResult registrationResult = registerUser(EMAIL);

    String refreshToken = extractRefreshToken(registrationResult);
    String tokenHash = hashToken(refreshToken);

    Instant now = Instant.now();

    jdbcTemplate.update(
        """
        UPDATE refresh_tokens
        SET created_at = ?,
            expires_at = ?
        WHERE token_hash = ?
        """,
        java.sql.Timestamp.from(now.minusSeconds(120)),
        java.sql.Timestamp.from(now.minusSeconds(60)),
        tokenHash);

    mockMvc
        .perform(post(REFRESH_URL).cookie(refreshCookie(refreshToken)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void refreshShouldReturnUnauthorizedWhenCookieIsMissing() throws Exception {
    mockMvc.perform(post(REFRESH_URL)).andExpect(status().isUnauthorized());
  }

  @Test
  void refreshShouldReturnUnauthorizedWhenTokenIsMalformed() throws Exception {
    mockMvc
        .perform(post(REFRESH_URL).cookie(refreshCookie("invalid-token")))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void logoutShouldRevokeRefreshTokenAndClearCookie() throws Exception {
    MvcResult registrationResult = registerUser(EMAIL);

    String refreshToken = extractRefreshToken(registrationResult);
    String tokenHash = hashToken(refreshToken);

    MvcResult logoutResult =
        mockMvc
            .perform(post(LOGOUT_URL).cookie(refreshCookie(refreshToken)))
            .andExpect(status().isNoContent())
            .andReturn();

    assertThat(getTokenRevokedAt(tokenHash)).isNotNull();

    String setCookie = logoutResult.getResponse().getHeader(HttpHeaders.SET_COOKIE);

    assertThat(setCookie)
        .contains("refreshToken=")
        .contains("Max-Age=0")
        .contains("HttpOnly")
        .contains("Path=/")
        .contains("SameSite=Lax");
  }

  @Test
  void logoutShouldReturnNoContentWhenCookieIsMissing() throws Exception {
    mockMvc.perform(post(LOGOUT_URL)).andExpect(status().isNoContent());
  }

  @Test
  void logoutShouldReturnNoContentWhenTokenIsMalformed() throws Exception {
    mockMvc
        .perform(post(LOGOUT_URL).cookie(refreshCookie("invalid-token")))
        .andExpect(status().isNoContent());
  }

  private MvcResult registerUser(String email) throws Exception {
    return mockMvc
        .perform(
            post(REGISTER_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerRequest(email)))
        .andExpect(status().isCreated())
        .andReturn();
  }

  private String registerRequest(String email) {
    return """
        {
          "username": "%s",
          "email": "%s",
          "password": "%s"
        }
        """
        .formatted(USERNAME, email, PASSWORD);
  }

  private String loginRequest(String email, String password) {
    return """
        {
          "email": "%s",
          "password": "%s"
        }
        """
        .formatted(email, password);
  }

  private String extractAccessToken(MvcResult result) throws Exception {
    return com.jayway.jsonpath.JsonPath.read(
        result.getResponse().getContentAsString(), "$.accessToken");
  }

  private String extractRefreshToken(MvcResult result) {
    Cookie cookie = result.getResponse().getCookie(REFRESH_COOKIE);

    assertThat(cookie).isNotNull();

    return cookie.getValue();
  }

  private Cookie refreshCookie(String value) {
    return new Cookie(REFRESH_COOKIE, value);
  }

  private boolean refreshTokenExists(String rawToken) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM refresh_tokens WHERE token_hash = ?)",
            Boolean.class,
            hashToken(rawToken)));
  }

  private Instant getTokenRevokedAt(String tokenHash) {
    return jdbcTemplate.queryForObject(
        "SELECT revoked_at FROM refresh_tokens WHERE token_hash = ?",
        (rs, rowNum) -> {
          java.sql.Timestamp timestamp = rs.getTimestamp("revoked_at");
          return timestamp == null ? null : timestamp.toInstant();
        },
        tokenHash);
  }

  private String getTokenReplacedBy(String tokenHash) {
    return jdbcTemplate.queryForObject(
        "SELECT replaced_by_token_id FROM refresh_tokens WHERE token_hash = ?",
        String.class,
        tokenHash);
  }

  private String hashToken(String token) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");

      return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 algorithm is not available", exception);
    }
  }
}
