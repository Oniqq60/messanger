package com.messenger.filter;

import com.messenger.service.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {
    private final RateLimitService rateLimitService;

    // Флаг для контроля поведения при сбое
    private final boolean failOpen = false; // false = блокировать при сбое Redis

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();
        String ip = getClientIp(request);

        // Применяем rate limiting только к auth endpoints
        if (path.contains("/Register") || path.contains("/Login")) {
            String key = path.contains("/Login")
                    ? "login:" + ip
                    : "register:" + ip;

            RateLimitService.RateLimitType type = path.contains("/Login")
                    ? RateLimitService.RateLimitType.LOGIN
                    : RateLimitService.RateLimitType.REGISTER;

            try {
                if (rateLimitService.tryConsume(key, type)) {
                    filterChain.doFilter(request, response);
                } else {
                    handleRateLimitExceeded(response, ip, path);
                }
            } catch (Exception e) {
                // ИСПРАВЛЕНО: Не пропускаем запрос при ошибке Redis
                log.error("Rate limit check FAILED, blocking request: ip={}, path={}", ip, path, e);

                if (failOpen) {
                    // Только для dev - пропускаем при сбое
                    log.warn("Fail-open mode: allowing request due to Redis failure");
                    filterChain.doFilter(request, response);
                } else {
                    // блокируем запрос
                    handleRateLimitError(response, ip, path);
                }
            }
        } else {
            filterChain.doFilter(request, response);
        }
    }

    private void handleRateLimitExceeded(HttpServletResponse response, String ip, String path) throws IOException {
        response.setStatus(429);
        response.setHeader("X-Rate-Limit-Retry-After-Seconds", "60");
        response.setHeader("Content-Type", "application/json");
        response.getWriter().write(
                "{\"error\":\"RATE_LIMIT_EXCEEDED\",\"message\":\"Too many requests. Please try again later.\"}"
        );
        log.warn("Rate limit exceeded for IP: {}, path: {}", ip, path);
    }

    // ДОБАВЛЕНО: Обработка ошибки Rate Limit сервиса
    private void handleRateLimitError(HttpServletResponse response, String ip, String path) throws IOException {
        response.setStatus(503);
        response.setHeader("Retry-After", "60");
        response.setHeader("Content-Type", "application/json");
        response.getWriter().write(
                "{\"error\":\"SERVICE_UNAVAILABLE\",\"message\":\"Rate limit service unavailable. Please try again later.\"}"
        );
        log.error("Rate limit service unavailable, blocking request: ip={}, path={}", ip, path);
    }

    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp;
        }
        return request.getRemoteAddr();
    }
}