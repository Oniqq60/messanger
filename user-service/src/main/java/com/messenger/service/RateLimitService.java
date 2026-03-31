package com.messenger.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class RateLimitService {

    private final RedisTemplate<String, Object> redisTemplate;

    // Лимиты
    private static final long LOGIN_LIMIT = 5;
    private static final long REGISTER_LIMIT = 10;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    /**
     * Проверяет rate limit используя Redis
     * @return true если запрос разрешён, false если лимит превышен
     */
    public boolean tryConsume(String key, RateLimitType type) {
        long limit = (type == RateLimitType.LOGIN) ? LOGIN_LIMIT : REGISTER_LIMIT;

        String redisKey = "ratelimit:" + key;

        // Атомарно увеличиваем счётчик
        Long count = redisTemplate.opsForValue().increment(redisKey);

        if (count != null && count == 1) {
            // Первый запрос — устанавливаем TTL
            redisTemplate.expire(redisKey, WINDOW.toSeconds(), TimeUnit.SECONDS);
        }

        // Проверяем, не превышен ли лимит
        if (count != null && count <= limit) {
            return true;
        }

        log.warn("Rate limit exceeded for key: {}, count: {}", key, count);
        return false;
    }

    public enum RateLimitType {
        LOGIN,
        REGISTER
    }
}