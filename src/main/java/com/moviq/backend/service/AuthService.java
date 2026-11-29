/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.entity.RefreshToken;
import com.moviq.backend.dto.AuthDtos.TokenResponse;
import com.moviq.backend.repository.RefreshTokenRepository;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.util.Hashing;
import com.moviq.backend.config.AppProperties;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.entity.AppUser;
import com.moviq.backend.dto.UserDto;
import com.moviq.backend.repository.AppUserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String INVALID = "Invalid username or password";

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final AuditService audit;
    private final AppProperties props;

    /** Failed attempts are counted even though the call ends in an exception, hence noRollbackFor. */
    @Transactional(noRollbackFor = {BadCredentialsException.class, LockedException.class})
    public TokenResponse login(String username, String password) {
        AppUser user = users.findByUsernameIgnoreCase(username.trim())
                .orElseThrow(() -> new BadCredentialsException(INVALID));
        if (!user.isActive()) {
            throw new BadCredentialsException("This account is disabled");
        }
        if (user.isLocked()) {
            throw new LockedException("Account locked after too many failed attempts. Ask an administrator to reset it.");
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            user.setFailedAttempts(user.getFailedAttempts() + 1);
            if (user.getFailedAttempts() >= props.login().maxFailedAttempts()) {
                user.setLocked(true);
                audit.record(user.getCompanyId(), user.getUsername(), "ACCOUNT_LOCKED", "User", user.getId(), null);
            }
            throw new BadCredentialsException(INVALID);
        }
        user.setFailedAttempts(0);
        user.setLastLoginAt(Instant.now());
        audit.record(user.getCompanyId(), user.getUsername(), "LOGIN", "User", user.getId(), null);
        return issue(user);
    }

    /** Rotates the refresh token. Re-use of a revoked token revokes every session of that user. */
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public TokenResponse refresh(String rawToken) {
        RefreshToken token = refreshTokens.findByTokenHash(Hashing.sha256(rawToken))
                .orElseThrow(() -> new BadCredentialsException("Session expired, please sign in again"));
        if (token.isRevoked()) {
            refreshTokens.revokeAllForUser(token.getUserId());
            throw new BadCredentialsException("Session expired, please sign in again");
        }
        if (token.getExpiresAt().isBefore(Instant.now())) {
            throw new BadCredentialsException("Session expired, please sign in again");
        }
        token.setRevoked(true);
        AppUser user = users.findById(token.getUserId())
                .filter(u -> u.isActive() && !u.isLocked())
                .orElseThrow(() -> new BadCredentialsException("Session expired, please sign in again"));
        return issue(user);
    }

    @Transactional
    public void logout(String rawToken) {
        refreshTokens.findByTokenHash(Hashing.sha256(rawToken)).ifPresent(t -> t.setRevoked(true));
    }

    @Transactional(readOnly = true)
    public UserDto me() {
        return users.findById(CurrentUser.get().userId()).map(UserDto::from)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Transactional
    public void changePassword(String current, String next) {
        AppUser user = users.findById(CurrentUser.get().userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!passwordEncoder.matches(current, user.getPasswordHash())) {
            throw new BusinessRuleException("WRONG_PASSWORD", "The current password is not correct");
        }
        user.setPasswordHash(passwordEncoder.encode(next));
        user.setMustChangePassword(false);
        refreshTokens.revokeAllForUser(user.getId());
        audit.record(user.getCompanyId(), user.getUsername(), "PASSWORD_CHANGED", "User", user.getId(), null);
    }

    private TokenResponse issue(AppUser user) {
        String raw = Hashing.randomToken(48);
        RefreshToken token = new RefreshToken();
        token.setUserId(user.getId());
        token.setTokenHash(Hashing.sha256(raw));
        token.setCreatedAt(Instant.now());
        token.setExpiresAt(Instant.now().plus(props.jwt().refreshTokenDays(), ChronoUnit.DAYS));
        refreshTokens.save(token);
        return new TokenResponse(tokenService.accessToken(user), raw, tokenService.accessTokenSeconds(),
                UserDto.from(user));
    }
}
