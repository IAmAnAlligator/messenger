package com.jeannimi.messenger.adapter.in.web.auth;

import com.jeannimi.messenger.adapter.in.web.auth.config.CookieProperties;
import com.jeannimi.messenger.adapter.in.web.auth.dto.AuthAccessResponse;
import com.jeannimi.messenger.adapter.in.web.auth.dto.LoginRequest;
import com.jeannimi.messenger.adapter.in.web.auth.dto.RegisterRequest;
import com.jeannimi.messenger.adapter.in.web.exception.ErrorResponse;
import com.jeannimi.messenger.application.auth.dto.AuthResult;
import com.jeannimi.messenger.application.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@SecurityRequirements
@Tag(
    name = "Authentication",
    description = "User registration, authentication and session management")
public class AuthController {

  private static final String REFRESH_COOKIE = "refreshToken";
  private static final String COOKIE_PATH = "/";
  private static final String SAME_SITE = "Lax";
  private static final Duration REFRESH_TOKEN_LIFETIME = Duration.ofDays(30);

  private final AuthService authService;
  private final CookieProperties cookieProperties;

  @PostMapping("/login")
  @Operation(
      summary = "Authenticate user",
      description =
          """
          Authenticates a user using email and password.

          On successful authentication:
          - Returns a JWT access token in the response body.
          - Sets a refresh token in an HttpOnly cookie.
          - Creates a new refresh token session.
          """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Authentication successful",
        content =
            @Content(
                mediaType = "application/json",
                schema = @Schema(implementation = AuthAccessResponse.class),
                examples =
                    @ExampleObject(
                        name = "Successful authentication",
                        value =
                            """
                            {
                              "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."
                            }
                            """))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid request data",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "message": "Field email: Invalid email",
                              "status": 400,
                              "timestamp": "2026-12-16T15:30:00.516019951Z"
                            }
                            """))),
    @ApiResponse(
        responseCode = "401",
        description = "Invalid email or password",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "message": "Invalid credentials",
                              "status": 401,
                              "timestamp": "2026-12-16T15:30:00.516019951Z"
                            }
                            """)))
  })
  public ResponseEntity<AuthAccessResponse> login(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "User login credentials",
              required = true,
              content =
                  @Content(
                      schema = @Schema(implementation = LoginRequest.class),
                      examples =
                          @ExampleObject(
                              name = "Login example",
                              value =
                                  """
                              {
                                "email": "alex@example.com",
                                "password": "SecurePass123"
                              }
                              """)))
          @RequestBody
          @Valid
          LoginRequest request) {

    return authResponse(authService.login(request.email(), request.password()), HttpStatus.OK);
  }

  @PostMapping("/register")
  @Operation(
      summary = "Register new user",
      description =
          """
          Creates a new user account.

          On successful registration:
          - Creates a user account.
          - Generates a unique user handle.
          - Creates default notification settings.
          - Returns a JWT access token.
          - Sets a refresh token in an HttpOnly cookie.
          """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "User successfully registered",
        content =
            @Content(
                schema = @Schema(implementation = AuthAccessResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."
                            }
                            """))),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid registration data",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "message": "Field username: Username is required",
                              "status": 400,
                              "timestamp": "2026-12-16T15:30:00.516019951Z"
                            }
                            """))),
    @ApiResponse(
        responseCode = "409",
        description = "Email already exists or a unique handle could not be generated",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "message": "Email already exists",
                              "status": 409,
                              "timestamp": "2026-12-16T15:30:00.516019951Z"
                            }
                            """)))
  })
  public ResponseEntity<AuthAccessResponse> register(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "New user registration details",
              required = true,
              content =
                  @Content(
                      schema = @Schema(implementation = RegisterRequest.class),
                      examples =
                          @ExampleObject(
                              name = "Registration example",
                              value =
                                  """
                              {
                                "username": "alex_dev",
                                "email": "alex@example.com",
                                "password": "SecurePass123"
                              }
                              """)))
          @RequestBody
          @Valid
          RegisterRequest request) {

    return authResponse(
        authService.register(request.username(), request.email(), request.password()),
        HttpStatus.CREATED);
  }

  @PostMapping("/refresh")
  @Operation(
      summary = "Refresh access token",
      description =
          """
          Generates a new access token and rotates the refresh token.

          The refresh token must be provided in the refreshToken cookie.

          The previous refresh token is invalidated after successful rotation.
          Reuse of an already rotated refresh token results in session revocation.
          """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Tokens successfully refreshed",
        content =
            @Content(
                schema = @Schema(implementation = AuthAccessResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."
                            }
                            """))),
    @ApiResponse(
        responseCode = "401",
        description = "Refresh token is missing, invalid, expired or already used",
        content =
            @Content(
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "Missing refresh token",
                      value =
                          """
                          {
                            "message": "No refresh token",
                            "status": 401,
                            "timestamp": "2026-12-16T15:30:00.516019951Z"
                          }
                          """),
                  @ExampleObject(
                      name = "Invalid refresh token",
                      value =
                          """
                          {
                            "message": "Invalid or expired refresh token",
                            "status": 401,
                            "timestamp": "2026-12-16T15:30:00.516019951Z"
                          }
                          """)
                }))
  })
  public ResponseEntity<AuthAccessResponse> refresh(
      @Parameter(
              name = REFRESH_COOKIE,
              description = "HttpOnly refresh token cookie",
              in = ParameterIn.COOKIE,
              required = false,
              schema = @Schema(type = "string"))
          @CookieValue(value = REFRESH_COOKIE, required = false)
          String refreshToken) {

    return authResponse(authService.refresh(refreshToken), HttpStatus.OK);
  }

  @PostMapping("/logout")
  @Operation(
      summary = "Logout user",
      description =
          """
          Revokes the current refresh token session and clears the refresh token cookie.

          If the refresh token is missing, invalid, expired or already revoked,
          the operation still completes successfully.

          This endpoint is idempotent.
          """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "204",
        description = "Logout successful. Refresh token cookie has been cleared.")
  })
  public ResponseEntity<Void> logout(
      @Parameter(
              name = REFRESH_COOKIE,
              description = "HttpOnly refresh token cookie",
              in = ParameterIn.COOKIE,
              required = false,
              schema = @Schema(type = "string"))
          @CookieValue(value = REFRESH_COOKIE, required = false)
          String refreshToken) {

    authService.logout(refreshToken);

    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, createRefreshCookie("", Duration.ZERO).toString())
        .build();
  }

  private ResponseCookie createRefreshCookie(String value, Duration maxAge) {
    return ResponseCookie.from(REFRESH_COOKIE, value == null ? "" : value)
        .httpOnly(true)
        .secure(cookieProperties.secure())
        .path(COOKIE_PATH)
        .sameSite(SAME_SITE)
        .maxAge(maxAge)
        .build();
  }

  private ResponseEntity<AuthAccessResponse> authResponse(AuthResult auth, HttpStatus status) {
    return ResponseEntity.status(status)
        .header(
            HttpHeaders.SET_COOKIE,
            createRefreshCookie(auth.refreshToken(), REFRESH_TOKEN_LIFETIME).toString())
        .body(new AuthAccessResponse(auth.accessToken()));
  }
}
