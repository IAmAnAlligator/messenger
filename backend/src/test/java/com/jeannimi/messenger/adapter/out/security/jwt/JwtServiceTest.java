package com.jeannimi.messenger.adapter.out.security.jwt;

import static com.jeannimi.messenger.application.auth.AuthTokenConstants.ACCESS_TOKEN_TYPE;
import static com.jeannimi.messenger.application.auth.AuthTokenConstants.REFRESH_TOKEN_TYPE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jeannimi.messenger.domain.user.Email;
import com.jeannimi.messenger.domain.user.Handle;
import com.jeannimi.messenger.domain.user.PasswordHash;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.domain.user.Username;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

  private static final String SECRET =
      "test-secret-key-for-jwt-service-unit-tests-32-bytes-minimum";

  private static final long ACCESS_EXPIRATION = 60_000L;
  private static final long REFRESH_EXPIRATION = 120_000L;

  private JwtService jwtService;
  private User user;

  @BeforeEach
  void setUp() {
    jwtService = new JwtService(SECRET, ACCESS_EXPIRATION, REFRESH_EXPIRATION);

    user =
        User.create(
            new UserId(UUID.fromString("018f0000-0000-7000-8000-000000000001")),
            new Handle("abc1234"),
            new Username("testuser"),
            new Email("test@example.com"),
            new PasswordHash("password-hash"),
            Role.USER);
  }

  @Test
  void shouldGenerateValidAccessToken() {
    String token = jwtService.generateAccessToken(user);

    assertNotNull(token);
    assertFalse(token.isBlank());
    assertTrue(jwtService.isTokenValid(token));
  }

  @Test
  void shouldGenerateValidRefreshToken() {
    String token = jwtService.generateRefreshToken(user);

    assertNotNull(token);
    assertFalse(token.isBlank());
    assertTrue(jwtService.isTokenValid(token));
  }

  @Test
  void shouldExtractUserIdFromAccessToken() {
    String token = jwtService.generateAccessToken(user);

    UserId extractedUserId = jwtService.extractUserId(token);

    assertEquals(user.getId(), extractedUserId);
  }

  @Test
  void shouldExtractUserIdFromRefreshToken() {
    String token = jwtService.generateRefreshToken(user);

    UserId extractedUserId = jwtService.extractUserId(token);

    assertEquals(user.getId(), extractedUserId);
  }

  @Test
  void shouldExtractRoleFromAccessToken() {
    String token = jwtService.generateAccessToken(user);

    String role = jwtService.extractRole(token);

    assertEquals(Role.USER.name(), role);
  }

  @Test
  void shouldExtractNullRoleFromRefreshToken() {
    String token = jwtService.generateRefreshToken(user);

    String role = jwtService.extractRole(token);

    assertEquals(null, role);
  }

  @Test
  void shouldExtractAccessTokenType() {
    String token = jwtService.generateAccessToken(user);

    String tokenType = jwtService.extractTokenType(token);

    assertEquals(ACCESS_TOKEN_TYPE, tokenType);
  }

  @Test
  void shouldExtractRefreshTokenType() {
    String token = jwtService.generateRefreshToken(user);

    String tokenType = jwtService.extractTokenType(token);

    assertEquals(REFRESH_TOKEN_TYPE, tokenType);
  }

  @Test
  void shouldExtractAccessTokenExpiration() {
    String token = jwtService.generateAccessToken(user);

    Instant expiration = jwtService.extractExpiration(token);

    assertNotNull(expiration);
    assertTrue(expiration.isAfter(Instant.now()));
    assertTrue(expiration.isBefore(Instant.now().plusMillis(ACCESS_EXPIRATION + 1000)));
  }

  @Test
  void shouldExtractRefreshTokenExpiration() {
    String token = jwtService.generateRefreshToken(user);

    Instant expiration = jwtService.extractExpiration(token);

    assertNotNull(expiration);
    assertTrue(expiration.isAfter(Instant.now()));
    assertTrue(expiration.isBefore(Instant.now().plusMillis(REFRESH_EXPIRATION + 1000)));
  }

  @Test
  void shouldReturnTrueForValidAccessToken() {
    String token = jwtService.generateAccessToken(user);

    assertTrue(jwtService.isTokenValid(token));
  }

  @Test
  void shouldReturnTrueForValidRefreshToken() {
    String token = jwtService.generateRefreshToken(user);

    assertTrue(jwtService.isTokenValid(token));
  }

  @Test
  void shouldReturnFalseForExpiredToken() {
    String token = createExpiredToken();

    assertFalse(jwtService.isTokenValid(token));
  }

  @Test
  void shouldReturnFalseForTokenWithInvalidSignature() {
    JwtService anotherJwtService =
        new JwtService(
            "another-secret-key-for-jwt-service-tests-32-bytes-minimum",
            ACCESS_EXPIRATION,
            REFRESH_EXPIRATION);

    String token = anotherJwtService.generateAccessToken(user);

    assertFalse(jwtService.isTokenValid(token));
  }

  @Test
  void shouldReturnFalseForMalformedToken() {
    assertFalse(jwtService.isTokenValid("not-a-jwt-token"));
  }

  @Test
  void shouldReturnFalseForEmptyToken() {
    assertFalse(jwtService.isTokenValid(""));
  }

  @Test
  void shouldReturnFalseForNullToken() {
    assertFalse(jwtService.isTokenValid(null));
  }

  @Test
  void shouldThrowExceptionWhenExtractingClaimsFromMalformedToken() {
    assertThrows(JwtException.class, () -> jwtService.extractTokenType("not-a-jwt-token"));
  }

  @Test
  void shouldThrowExceptionWhenExtractingClaimsFromNullToken() {
    assertThrows(IllegalArgumentException.class, () -> jwtService.extractTokenType(null));
  }

  @Test
  void shouldThrowExceptionWhenSecretIsTooShort() {
    assertThrows(
        WeakKeyException.class,
        () -> new JwtService("short-secret", ACCESS_EXPIRATION, REFRESH_EXPIRATION));
  }

  @Test
  void shouldGenerateUniqueRefreshTokensForSameUser() {
    String firstToken = jwtService.generateRefreshToken(user);
    String secondToken = jwtService.generateRefreshToken(user);

    assertNotEquals(firstToken, secondToken);
    assertNotEquals(extractJwtId(firstToken), extractJwtId(secondToken));
  }

  @Test
  void shouldGenerateUniqueAccessTokensForSameUser() {
    String firstToken = jwtService.generateAccessToken(user);
    String secondToken = jwtService.generateAccessToken(user);

    assertNotEquals(firstToken, secondToken);
    assertNotEquals(extractJwtId(firstToken), extractJwtId(secondToken));
  }

  @Test
  void shouldGenerateAccessTokenWithJwtId() {
    String token = jwtService.generateAccessToken(user);

    assertNotNull(extractJwtId(token));
  }

  @Test
  void shouldGenerateRefreshTokenWithJwtId() {
    String token = jwtService.generateRefreshToken(user);

    assertNotNull(extractJwtId(token));
  }

  private String extractJwtId(String token) {
    SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getId();
  }

  private String createExpiredToken() {
    SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    Instant now = Instant.now();

    return Jwts.builder()
        .id(UUID.randomUUID().toString())
        .subject(user.getId().value().toString())
        .claim("role", user.getRole().name())
        .claim("token_type", ACCESS_TOKEN_TYPE)
        .issuedAt(Date.from(now.minusSeconds(120)))
        .expiration(Date.from(now.minusSeconds(60)))
        .signWith(key)
        .compact();
  }
}
