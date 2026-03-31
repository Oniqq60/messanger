package com.messenger.service;

import com.messenger.dto.*;
import com.messenger.entity.AuditEvent;
import com.messenger.entity.RefreshToken;
import com.messenger.entity.User;
import com.messenger.metrics.UserMetrics;
import com.messenger.repository.AuditEventRepository;
import com.messenger.repository.RefreshTokenRepository;
import com.messenger.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditEventRepository auditEventRepository;
    private final PasswordEncoder passwordEncoder;
    private final RedisTokenService redisTokenService;
    private final UserEventPublisher eventPublisher;
    private final UserMetrics userMetrics;
    private final KeycloakService keycloakService;

    private static final long ACCESS_TOKEN_TTL_SECONDS = 15 * 60;
    private static final long REFRESH_TOKEN_TTL_SECONDS = 30L * 24 * 60 * 60;

    // =================================================================
    // 🔹 REGISTER
    // =================================================================
    @Transactional
    public AuthResponseDto register(RegisterRequestDto request) {
        long startTime = System.currentTimeMillis();

        try {
            if (userRepository.existsByPhone(request.getPhone())) {
                throw new IllegalArgumentException("User with this phone already exists");
            }

            String email = normalizeEmail(request.getEmail());
            if (email != null && userRepository.existsByEmail(email)) {
                throw new IllegalArgumentException("User with this email already exists");
            }

            User.IdentityType identityType = request.getPhone() != null && !request.getPhone().isEmpty()
                    ? User.IdentityType.PHONE
                    : User.IdentityType.EMAIL;

            User user = User.builder()
                    .phone(identityType == User.IdentityType.PHONE ? request.getPhone() : null)
                    .email(normalizeEmail(request.getEmail()))
                    .username(request.getUsername())
                    .passwordHash(passwordEncoder.encode(request.getPassword()))
                    .primaryIdentityType(identityType)
                    .isActive(true)
                    .isVerified(false)
                    .build();

            userRepository.save(user);
            keycloakService.createUserInKeycloak(
                    user.getId(),
                    user.getPhone(),
                    request.getPassword(),  // Передаём пароль ТОЛЬКО внутри сервиса, не логируем
                    user.getEmail()
            );
            eventPublisher.publishUserRegistered(user);

            logAudit(user.getId(), "REGISTER_SUCCESS", request.getIpAddress(), request.getUserAgent());

            return generateTokenPair(user, request.getUserAgent(), request.getIpAddress());

        } finally {
            long duration = System.currentTimeMillis() - startTime;
            userMetrics.recordRegistration(duration);  // ✅ Запись метрики
        }
    }

    // =================================================================
    // 🔹 LOGIN
    // =================================================================
    @Transactional
    public AuthResponseDto login(AuthRequestDto request) {
        long startTime = System.currentTimeMillis();
        boolean success = false;

        try {
            User user = userRepository
                    .findByPhoneAndIsActiveTrueAndDeletedAtIsNull(request.getPhone())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid phone or password"));

            if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
                logAudit(null, "LOGIN_FAILED_INVALID_PASSWORD", request.getIpAddress(), request.getUserAgent(),
                        Map.of("phone", request.getPhone()));
                throw new IllegalArgumentException("Invalid phone or password");
            }

            user.setLastSeenAt(Instant.now());
            userRepository.save(user);
            logAudit(user.getId(), "LOGIN_SUCCESS", request.getIpAddress(), request.getUserAgent());

            success = true;
            return generateTokenPair(user, request.getUserAgent(), request.getIpAddress());

        } finally {
            long duration = System.currentTimeMillis() - startTime;
            userMetrics.recordLogin(duration, success);  // ✅ Запись метрики с флагом успеха
        }
    }

    // =================================================================
    // 🔹 REFRESH TOKEN
    // =================================================================
    @Transactional
    public AuthResponseDto refreshToken(RefreshTokenRequestDto request) {
        String tokenHash = hashToken(request.getRefreshToken());

        if (!redisTokenService.isValidToken(tokenHash)) {
            throw new IllegalArgumentException("Invalid or revoked refresh token");
        }

        RefreshToken refreshToken = refreshTokenRepository
                .findByTokenHash(tokenHash)
                .filter(RefreshToken::isValid)
                .orElseThrow(() -> new IllegalArgumentException("Refresh token not found"));

        User user = userRepository
                .findByIdAndIsActiveTrueAndDeletedAtIsNull(refreshToken.getUserId())
                .orElseThrow(() -> new IllegalArgumentException("User not found or inactive"));

        String newToken = UUID.randomUUID().toString();
        String newTokenHash = hashToken(newToken);
        String oldJti = refreshToken.getId().toString();

        boolean rotated = redisTokenService.rotateToken(
                tokenHash,
                newTokenHash,
                oldJti,
                Map.of(
                        "userId", user.getId().toString(),
                        "expiresAt", Instant.now().plusSeconds(REFRESH_TOKEN_TTL_SECONDS).toEpochMilli()
                ),
                REFRESH_TOKEN_TTL_SECONDS
        );

        if (!rotated) {
            revokeAllUserTokens(user.getId());
            logAudit(user.getId(), "TOKEN_REPLAY_DETECTED", null, null);
            throw new SecurityException("Token replay detected. All sessions revoked.");
        }

        RefreshToken newRefreshToken = RefreshToken.builder()
                .userId(user.getId())
                .tokenHash(newTokenHash)
                .expiresAt(Instant.now().plusSeconds(REFRESH_TOKEN_TTL_SECONDS))
                .userAgent(refreshToken.getUserAgent())
                .ipAddress(refreshToken.getIpAddress())
                .build();
        refreshTokenRepository.save(newRefreshToken);

        userMetrics.recordTokenRefresh();  // ✅ Метрика ротации

        return AuthResponseDto.builder()
                .accessToken(generateAccessToken(user))
                .refreshToken(newToken)
                .userId(user.getId().toString())
                .username(user.getUsername())
                .expiresIn(ACCESS_TOKEN_TTL_SECONDS)
                .build();
    }

    // =================================================================
    // 🔹 LOGOUT
    // =================================================================
    @Transactional
    public void logout(String refreshTokenPlain, String ipAddress) {
        if (refreshTokenPlain == null || refreshTokenPlain.isEmpty()) {
            return;
        }

        String tokenHash = hashToken(refreshTokenPlain);

        refreshTokenRepository.findByTokenHash(tokenHash)
                .ifPresent(token -> {
                    logAudit(token.getUserId(), "LOGOUT_SUCCESS", ipAddress, null);
                    userRepository.findById(token.getUserId())
                            .ifPresent(u -> {
                                u.setLastSeenAt(Instant.now());
                                userRepository.save(u);
                            });
                });

        redisTokenService.revokeToken(tokenHash, REFRESH_TOKEN_TTL_SECONDS);

        refreshTokenRepository.findByTokenHash(tokenHash)
                .ifPresent(token -> {
                    token.revoke();
                    refreshTokenRepository.save(token);
                });

        userMetrics.recordLogout();  // ✅ Метрика логаута
    }

    // =================================================================
    // 🔹 Вспомогательные методы
    // =================================================================
    private AuthResponseDto generateTokenPair(User user, String userAgent, String ipAddress) {
        String refreshToken = UUID.randomUUID().toString();
        String tokenHash = hashToken(refreshToken);

        redisTokenService.saveToken(
                tokenHash,
                Map.of(
                        "userId", user.getId().toString(),
                        "expiresAt", Instant.now().plusSeconds(REFRESH_TOKEN_TTL_SECONDS).toEpochMilli()
                ),
                REFRESH_TOKEN_TTL_SECONDS
        );

        RefreshToken refreshTokenEntity = RefreshToken.builder()
                .userId(user.getId())
                .tokenHash(tokenHash)
                .expiresAt(Instant.now().plusSeconds(REFRESH_TOKEN_TTL_SECONDS))
                .userAgent(userAgent)
                .ipAddress(ipAddress)
                .build();
        refreshTokenRepository.save(refreshTokenEntity);

        return AuthResponseDto.builder()
                .accessToken(generateAccessToken(user))
                .refreshToken(refreshToken)
                .userId(user.getId().toString())
                .username(user.getUsername())
                .expiresIn(ACCESS_TOKEN_TTL_SECONDS)
                .build();
    }

    private String generateAccessToken(User user) {
        try {
            // ✅ Реальный вызов Keycloak для получения подписанного JWT
            return keycloakService.generateAccessToken(
                    user.getId(),
                    user.getUsername(),
                    user.getPhone()
            );
        } catch (Exception e) {
            log.error("Failed to generate Keycloak token for user {}", user.getId(), e);
            // ⚠️ В продакшене лучше выбросить исключение, а не возвращать mock
            throw new RuntimeException("Token generation failed", e);
        }
    }

    private String hashToken(String token) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new RuntimeException("Token hashing failed", e);
        }
    }

    private void logAudit(UUID userId, String action, String ipAddress, String userAgent) {
        logAudit(userId, action, ipAddress, userAgent, null);
    }

    private void logAudit(UUID userId, String action, String ipAddress, String userAgent, Map<String, Object> metadata) {
        AuditEvent event = AuditEvent.builder()
                .userId(userId)
                .action(action)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .metadata(metadata)
                .build();
        auditEventRepository.save(event);
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;  // Пустой → NULL, чтобы UNIQUE не конфликтовал
        }
        return email.trim().toLowerCase();
    }

    private void revokeAllUserTokens(UUID userId) {
        refreshTokenRepository.revokeAllByUserId(userId, Instant.now());
    }
}


