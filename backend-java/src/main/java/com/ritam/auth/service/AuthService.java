package com.ritam.auth.service;

import com.ritam.audit.service.AuditService;
import com.ritam.auth.dto.AuthDtos.*;
import com.ritam.auth.entity.RefreshToken;
import com.ritam.auth.repository.RefreshTokenRepository;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.util.Sha256Util;
import com.ritam.config.RitamProperties;
import com.ritam.organization.entity.Organization;
import com.ritam.organization.repository.OrganizationRepository;
import com.ritam.security.JwtTokenProvider;
import com.ritam.security.RitamUserDetails;
import com.ritam.user.entity.Role;
import com.ritam.user.entity.User;
import com.ritam.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final RitamProperties properties;
    private final AuditService auditService;

    @Transactional
    public TokenResponse register(RegisterRequest req) {
        if (userRepository.existsByEmailIgnoreCase(req.email())) {
            throw new BadRequestException("Email already registered");
        }

        String orgName = (req.organizationName() != null && !req.organizationName().isBlank())
                ? req.organizationName().trim()
                : req.email().trim().toLowerCase() + " Organization";

        Organization org = organizationRepository.findByNameIgnoreCase(orgName)
                .orElseGet(() -> organizationRepository.save(Organization.builder()
                        .name(orgName)
                        .orgType("DEVELOPER")
                        .contactEmail(req.email().trim().toLowerCase())
                        .build()));

        // Prevent self-registration escalation to ADMIN
        Role assignedRole = (req.role() == null || req.role() == Role.ADMIN) ? Role.DEVELOPER : req.role();

        User user = userRepository.save(User.builder()
                .email(req.email().trim().toLowerCase())
                .hashedPassword(passwordEncoder.encode(req.password()))
                .fullName(req.fullName())
                .role(assignedRole)
                .organizationId(org.getId())
                .active(true)
                .build());

        auditService.record(user.getId(), org.getId(), "USER_REGISTERED", "User", user.getId().toString(),
                Map.of("email", user.getEmail(), "role", user.getRole().name()));

        return issueTokens(user);
    }

    @Transactional
    public TokenResponse login(String email, String rawPassword) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BadCredentialsException("Incorrect email or password"));

        if (!passwordEncoder.matches(rawPassword, user.getHashedPassword())) {
            throw new BadCredentialsException("Incorrect email or password");
        }
        if (!user.isActive()) {
            throw new BadRequestException("Inactive user");
        }

        auditService.record(user.getId(), user.getOrganizationId(), "USER_LOGIN", "User", user.getId().toString(),
                Map.of("email", user.getEmail()));

        return issueTokens(user);
    }

    @Transactional
    public TokenResponse refresh(String rawRefreshToken) {
        String hash = Sha256Util.sha256Hex(rawRefreshToken);
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BadRequestException("Invalid refresh token"));

        if (token.isRevoked() || token.getExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new BadRequestException("Refresh token expired or revoked");
        }

        token.setRevoked(true);
        refreshTokenRepository.save(token);

        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new BadRequestException("User not found"));

        return issueTokens(user);
    }

    @Transactional
    public void logout(UUID userId) {
        refreshTokenRepository.revokeAllForUser(userId);
    }

    public UserMeResponse me(RitamUserDetails details) {
        return new UserMeResponse(
                details.getUserId(),
                details.getEmail(),
                details.getFullName(),
                details.getRole(),
                details.getOrganizationId(),
                details.isActive()
        );
    }

    private TokenResponse issueTokens(User user) {
        String accessToken = jwtTokenProvider.generateAccessToken(
                user.getId(), user.getEmail(), user.getRole(), user.getOrganizationId());

        String rawRefresh = UUID.randomUUID() + "." + UUID.randomUUID();
        refreshTokenRepository.save(RefreshToken.builder()
                .userId(user.getId())
                .tokenHash(Sha256Util.sha256Hex(rawRefresh))
                .expiresAt(OffsetDateTime.now().plusDays(properties.getSecurity().getRefreshTokenExpirationDays()))
                .revoked(false)
                .build());

        return new TokenResponse(accessToken, rawRefresh, "bearer");
    }
}
