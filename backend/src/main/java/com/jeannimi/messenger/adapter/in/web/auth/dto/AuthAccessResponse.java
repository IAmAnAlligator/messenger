package com.jeannimi.messenger.adapter.in.web.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Authentication response containing an access token")
public record AuthAccessResponse(
    @Schema(
            description = "JWT access token used to authenticate API requests",
            example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJhbGV4X2RldiJ9.signature",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String accessToken) {}
