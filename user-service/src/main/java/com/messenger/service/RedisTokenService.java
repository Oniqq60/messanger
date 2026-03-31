package com.messenger.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class RedisTokenService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    // ✅ ИЗМЕНЕНИЕ: Long вместо String
    private DefaultRedisScript<Long> rotateScript;

    @PostConstruct
    public void init() throws IOException {
        Resource resource = new ClassPathResource("lua/rotate_refresh_token.lua");
        String scriptContent = new String(
                resource.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8
        );
        // ✅ ИЗМЕНЕНИЕ: Long.class вместо String.class
        rotateScript = new DefaultRedisScript<>(scriptContent, Long.class);
    }

    public boolean rotateToken(String oldTokenHash, String newTokenHash, String oldJti,
                               Map<String, Object> newTokenData, long newTtlSeconds) {
        try {
            // ✅ ИЗМЕНЕНИЕ: передаём newTtlSeconds как Long, не как String!
            Long result = redisTemplate.execute(
                    rotateScript,
                    Arrays.asList(
                            "refresh:" + oldTokenHash,   // KEYS[1]
                            "refresh:" + newTokenHash,    // KEYS[2]
                            "revoked:" + oldJti           // KEYS[3]
                    ),
                    objectMapper.writeValueAsString(newTokenData),  // ARGV[1] — JSON string
                    newTtlSeconds,   // ✅ ARGV[2] — Long (число секунд для EX)
                    newTtlSeconds    // ✅ ARGV[3] — Long (число секунд для EX)
            );

            // ✅ Проверяем: 1 = успех, 0 = ошибка
            return result != null && result == 1L;

        } catch (Exception e) {
            log.error("Failed to rotate token", e);
            return false;
        }
    }

    public boolean isValidToken(String tokenHash) {
        Boolean exists = redisTemplate.hasKey("refresh:" + tokenHash);
        Boolean revoked = redisTemplate.hasKey("revoked:" + tokenHash);
        return Boolean.TRUE.equals(exists) && !Boolean.TRUE.equals(revoked);
    }

    public void revokeToken(String tokenHash, long ttlSeconds) {
        redisTemplate.delete("refresh:" + tokenHash);
        redisTemplate.opsForValue().set(
                "revoked:" + tokenHash,
                "1",
                ttlSeconds,
                java.util.concurrent.TimeUnit.SECONDS
        );
    }

    public void saveToken(String tokenHash, Map<String, Object> tokenData, long ttlSeconds) {
        try {
            redisTemplate.opsForValue().set(
                    "refresh:" + tokenHash,
                    objectMapper.writeValueAsString(tokenData),
                    ttlSeconds,
                    java.util.concurrent.TimeUnit.SECONDS
            );
        } catch (Exception e) {
            log.error("Failed to save token", e);
        }
    }
}