package com.jeannimi.messenger.adapter.in.web.auth.dto;

import com.jeannimi.messenger.domain.user.Password;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "User login credentials")
public record LoginRequest(
    @Schema(
            description = "User email address",
            example = "alex@example.com",
            format = "email",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email")
        @Size(
            max = com.jeannimi.messenger.domain.user.Email.MAX_EMAIL_LENGTH,
            message = "Email must not exceed 255 characters")
        String email,
    @Schema(
            description = "User password",
            example = "SecurePass123",
            minLength = Password.MIN_PASSWORD_LENGTH,
            maxLength = Password.MAX_PASSWORD_LENGTH,
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "Password is required")
        @Size(
            min = Password.MIN_PASSWORD_LENGTH,
            max = Password.MAX_PASSWORD_LENGTH,
            message = "Password must be between {min} and {max} characters")
        String password) {}
