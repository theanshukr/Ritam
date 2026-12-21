package com.ritam.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ritam.user.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {

    public record RegisterRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, message = "Password must be at least 8 characters") String password,
            @NotBlank @JsonProperty("full_name") String fullName,
            Role role,
            @JsonProperty("organization_name") String organizationName
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record RefreshRequest(
            @NotBlank @JsonProperty("refresh_token") String refreshToken
    ) {}

    public record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("refresh_token") String refreshToken,
            @JsonProperty("token_type") String tokenType
    ) {}

    public record UserMeResponse(
            UUID id,
            String email,
            @JsonProperty("full_name") String fullName,
            Role role,
            @JsonProperty("organization_id") UUID organizationId,
            boolean active
    ) {}
}
