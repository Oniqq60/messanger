// src/main/java/com/messenger/service/UserProfileService.java

package com.messenger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.messenger.dto.UserProfileResponseDto;
import com.messenger.entity.User;
import com.messenger.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserProfileService {
    private final UserRepository userRepository;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String PROFILE_CACHE_KEY_PREFIX = "user:";
    private static final long PROFILE_CACHE_TTL_MINUTES = 10;

    @Transactional(readOnly = true)
    // ✅ ИСПРАВЛЕНО: Используем ТОЛЬКО Spring Cache abstraction
    @Cacheable(
            value = "userProfiles",
            key = "#userId.toString()",
            condition = "#userId != null",
            unless = "#result == null"
    )
    public UserProfileResponseDto getProfile(UUID userId) {
        // ✅ УДАЛЕНО: Ручное управление Redis (теперь Spring Cache делает это)
        log.debug("Loading profile from DB (cache managed by Spring): userId={}", userId);

        User user = userRepository
                .findByIdAndIsActiveTrueAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found or inactive"));

        boolean isOnline = Boolean.TRUE.equals(
                redisTemplate.hasKey("presence:" + userId.toString())
        );

        return UserProfileResponseDto.builder()
                .id(user.getId().toString())
                .username(user.getUsername())
                .avatarUrl(user.getAvatarUrl())
                .bio(user.getBio())
                .isVerified(user.getIsVerified())
                .createdAt(user.getCreatedAt())
                .lastSeenAt(user.getLastSeenAt())
                .presence(new UserProfileResponseDto.PresenceInfo(isOnline, user.getLastSeenAt()))
                .build();
    }

    @Transactional
    @CacheEvict(value = "userProfiles", key = "#userId.toString()")
    public UserProfileResponseDto updateProfile(UUID userId, String username,
                                                String avatarUrl, String bio) {
        User user = userRepository
                .findByIdAndIsActiveTrueAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found or inactive"));

        if (username != null && !username.isEmpty()) user.setUsername(username);
        if (avatarUrl != null) user.setAvatarUrl(avatarUrl);
        if (bio != null) user.setBio(bio);

        userRepository.save(user);

        // ✅ УДАЛЕНО: invalidateCache(userId) - @CacheEvict делает это
        log.debug("Profile updated and cache evicted: userId={}", userId);

        return getProfile(userId);
    }
}