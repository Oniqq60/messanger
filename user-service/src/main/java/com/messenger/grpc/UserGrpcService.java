package com.messenger.grpc;
import com.messenger.dto.RegisterRequestDto;
import com.messenger.dto.AuthResponseDto;
import com.messenger.dto.AuthRequestDto;
import com.messenger.dto.RefreshTokenRequestDto;
import com.messenger.dto.UserProfileResponseDto;

// ✅ Сервисы
import com.messenger.service.AuthService;
import com.messenger.service.UserProfileService;

// ✅ gRPC + Spring
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.UUID;

/**
 * gRPC сервис для управления пользователями
 *
 * <p>Предоставляет методы для:</p>
 * <ul>
 *   <li>Регистрации новых пользователей</li>
 *   <li>Аутентификации (логин/логаут)</li>
 *   <li>Управления профилем</li>
 *   <li>Обновления токенов</li>
 * </ul>
 *
 * @see AuthService
 * @see UserProfileService
 */
@GrpcService
@RequiredArgsConstructor
@Slf4j
public class UserGrpcService extends UserServiceGrpc.UserServiceImplBase {

    private final AuthService authService;
    private final UserProfileService userProfileService;

    // =================================================================
    // 🔹 REGISTER
    // =================================================================
    @Override
    public void register(RegisterRequest request, StreamObserver<AuthResponse> responseObserver) {
        try {
            // ✅ Proto → DTO (конвертация)
            var dto = RegisterRequestDto.builder()
                    .phone(request.getPhone())
                    .email(request.hasEmail() ? request.getEmail() : null)
                    .username(request.getUsername())
                    .password(request.getPassword())
                    // ✅ Проверяем, передано ли поле в proto
                    .userAgent(request.hasUserAgent() ? request.getUserAgent() : null)
                    .ipAddress(request.hasIpAddress() ? request.getIpAddress() : null)
                    .build();

            // ✅ Вызов бизнес-логики (DTO → DTO)
            AuthResponseDto result = authService.register(dto);

            // ✅ DTO → Proto (конвертация)
            var response = AuthResponse.newBuilder()  // ← newBuilder() есть у proto!
                    .setAccessToken(result.getAccessToken())
                    .setRefreshToken(result.getRefreshToken())
                    .setUserId(result.getUserId())
                    .setUsername(result.getUsername())
                    .setExpiresIn(result.getExpiresIn())
                    .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();

        } catch (IllegalArgumentException e) {
            responseObserver.onError(io.grpc.Status.INVALID_ARGUMENT
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("Unexpected error during registration", e);
            responseObserver.onError(io.grpc.Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }

    // =================================================================
    // 🔹 LOGIN
    // =================================================================
    @Override
    public void login(LoginRequest request, StreamObserver<AuthResponse> responseObserver) {
        try {
            var dto = AuthRequestDto.builder()
                    .phone(request.getPhone())
                    .password(request.getPassword())
                    .userAgent(request.hasUserAgent() ? request.getUserAgent() : null)
                    .ipAddress(request.hasIpAddress() ? request.getIpAddress() : null)
                    .build();

            AuthResponseDto result = authService.login(dto);

            var response = AuthResponse.newBuilder()
                    .setAccessToken(result.getAccessToken())
                    .setRefreshToken(result.getRefreshToken())
                    .setUserId(result.getUserId())
                    .setUsername(result.getUsername())
                    .setExpiresIn(result.getExpiresIn())
                    .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();

        } catch (IllegalArgumentException e) {
            responseObserver.onError(io.grpc.Status.INVALID_ARGUMENT
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("Unexpected error during login", e);
            responseObserver.onError(io.grpc.Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }

    // =================================================================
    // 🔹 REFRESH TOKEN
    // =================================================================
    @Override
    public void refreshToken(RefreshTokenRequest request, StreamObserver<AuthResponse> responseObserver) {
        try {
            var dto = new RefreshTokenRequestDto(request.getRefreshToken());
            AuthResponseDto result = authService.refreshToken(dto);

            var response = AuthResponse.newBuilder()
                    .setAccessToken(result.getAccessToken())
                    .setRefreshToken(result.getRefreshToken())
                    .setUserId(result.getUserId())
                    .setUsername(result.getUsername())
                    .setExpiresIn(result.getExpiresIn())
                    .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();

        } catch (IllegalArgumentException e) {
            responseObserver.onError(io.grpc.Status.INVALID_ARGUMENT
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("Unexpected error during token refresh", e);
            responseObserver.onError(io.grpc.Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }

    // =================================================================
    // 🔹 LOGOUT
    // =================================================================
    @Override
    public void logout(LogoutRequest request, StreamObserver<LogoutResponse> responseObserver) {
        try {
            authService.logout(
                    request.getRefreshToken(),
                    request.hasIpAddress() ? request.getIpAddress() : null
            );

            var response = LogoutResponse.newBuilder()
                    .setSuccess(true)
                    .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();

        } catch (Exception e) {
            log.error("Unexpected error during logout", e);
            responseObserver.onError(io.grpc.Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }

    // =================================================================
// 🔹 GET USER PROFILE
// =================================================================
    @Override
    public void getUserProfile(UserProfileRequest request, StreamObserver<UserProfileResponse> responseObserver) {
        try {
            UUID userId = UUID.fromString(request.getUserId());
            UserProfileResponseDto result = userProfileService.getProfile(userId);

            // ✅ ИСПРАВЛЕНО: Заполняем ВСЕ поля ответа
            var responseBuilder = UserProfileResponse.newBuilder()
                    .setId(result.getId())
                    .setUsername(result.getUsername())
                    .setAvatarUrl(result.getAvatarUrl() != null ? result.getAvatarUrl() : "")
                    .setBio(result.getBio() != null ? result.getBio() : "")
                    .setIsVerified(result.isVerified())
                    .setCreatedAt(result.getCreatedAt().toEpochMilli());

            if (result.getLastSeenAt() != null) {
                responseBuilder.setLastSeenAt(result.getLastSeenAt().toEpochMilli());
            }

            // Заполняем PresenceInfo
            if (result.getPresence() != null) {
                var presenceBuilder = PresenceInfo.newBuilder()
                        .setOnline(result.getPresence().isOnline());
                if (result.getPresence().getLastSeen() != null) {
                    presenceBuilder.setLastSeen(result.getPresence().getLastSeen().toEpochMilli());
                }
                responseBuilder.setPresence(presenceBuilder.build());
            } else {
                responseBuilder.setPresence(PresenceInfo.newBuilder()
                        .setOnline(false)
                        .build());
            }

            responseObserver.onNext(responseBuilder.build());
            responseObserver.onCompleted();

        } catch (IllegalArgumentException e) {
            responseObserver.onError(io.grpc.Status.INVALID_ARGUMENT
                    .withDescription("Invalid user ID format: " + e.getMessage())
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("Unexpected error getting profile", e);
            responseObserver.onError(io.grpc.Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }

    // =================================================================
// 🔹 UPDATE USER PROFILE
// =================================================================
    @Override
    public void updateUserProfile(UpdateUserProfileRequest request,
                                  StreamObserver<UserProfileResponse> responseObserver) {
        try {
            UUID userId = UUID.fromString(request.getUserId());
            UserProfileResponseDto result = userProfileService.updateProfile(
                    userId,
                    request.hasUsername() ? request.getUsername() : null,
                    request.hasAvatarUrl() ? request.getAvatarUrl() : null,
                    request.hasBio() ? request.getBio() : null
            );

            // ИСПРАВЛЕНО: Заполняем ВСЕ поля ответа
            var responseBuilder = UserProfileResponse.newBuilder()
                    .setId(result.getId())
                    .setUsername(result.getUsername())
                    .setAvatarUrl(result.getAvatarUrl() != null ? result.getAvatarUrl() : "")
                    .setBio(result.getBio() != null ? result.getBio() : "")
                    .setIsVerified(result.isVerified())
                    .setCreatedAt(result.getCreatedAt().toEpochMilli());

            if (result.getLastSeenAt() != null) {
                responseBuilder.setLastSeenAt(result.getLastSeenAt().toEpochMilli());
            }

            if (result.getPresence() != null) {
                var presenceBuilder = PresenceInfo.newBuilder()
                        .setOnline(result.getPresence().isOnline());
                if (result.getPresence().getLastSeen() != null) {
                    presenceBuilder.setLastSeen(result.getPresence().getLastSeen().toEpochMilli());
                }
                responseBuilder.setPresence(presenceBuilder.build());
            }

            responseObserver.onNext(responseBuilder.build());
            responseObserver.onCompleted();

        } catch (IllegalArgumentException e) {
            responseObserver.onError(io.grpc.Status.INVALID_ARGUMENT
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("Unexpected error updating profile", e);
            responseObserver.onError(io.grpc.Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }
}