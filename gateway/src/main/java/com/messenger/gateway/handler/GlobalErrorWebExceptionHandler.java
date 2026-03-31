package com.messenger.gateway.handler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.error.ErrorAttributes;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@Order(-2)
@Slf4j
public class GlobalErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    private final ErrorAttributes errorAttributes;
    private final ServerCodecConfigurer codecConfigurer;
    private final ApplicationContext applicationContext;

    public GlobalErrorWebExceptionHandler(
            ErrorAttributes errorAttributes,
            ServerCodecConfigurer codecConfigurer,
            ApplicationContext applicationContext) {
        this.errorAttributes = errorAttributes;
        this.codecConfigurer = codecConfigurer;
        this.applicationContext = applicationContext;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        // ✅ Если ответ уже закоммичен — ничего не делаем
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }

        final HttpStatusCode status = determineStatus(ex);
        final String message = determineMessage(ex, status);
        final Map<String, Object> errorBody = buildErrorBody(exchange, ex, status, message);

        logError(exchange, ex, status);

        // ✅ Настраиваем ответ
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);

        // ✅ Сериализуем в JSON и пишем в ответ
        String json = toJson(errorBody);
        DataBuffer buffer = exchange.getResponse()
                .bufferFactory()
                .wrap(json.getBytes(StandardCharsets.UTF_8));

        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private HttpStatusCode determineStatus(Throwable error) {
        // ✅ АГРЕССИВНОЕ ЛОГИРОВАНИЕ для отладки
        log.error("🔍 determineStatus ENTRY: class={}, msg={}, cause={}",
                error.getClass().getName(),
                error.getMessage(),
                error.getCause() != null ? error.getCause().getClass().getName() + ": " + error.getCause().getMessage() : "null",
                error);

        // ✅ 1. Spring Security auth errors → 401
        if (error instanceof org.springframework.security.authentication.AuthenticationServiceException) {
            log.error("🔐 AuthServiceException → 401");
            return HttpStatusCode.valueOf(401);
        }

        if (error instanceof org.springframework.security.oauth2.jwt.JwtException) {
            log.error("🔐 JwtException → 401");
            return HttpStatusCode.valueOf(401);
        }

        // ✅ 2. Gateway-specific
        if (error instanceof org.springframework.cloud.gateway.support.NotFoundException) {
            log.error("🔐 NotFoundException → 504");
            return HttpStatusCode.valueOf(504);
        }

        // ✅ 3. Connection errors → 502
        String errorClassName = error.getClass().getName();
        if (errorClassName.contains("ConnectException") ||
                errorClassName.contains("AnnotatedConnectException") ||
                errorClassName.contains("ConnectionRefused") ||
                errorClassName.contains("AbstractChannel")) {
            log.error("🔐 Connection error → 502");
            return HttpStatusCode.valueOf(502);
        }

        if (error instanceof java.util.concurrent.TimeoutException) {
            log.error("🔐 TimeoutException → 504");
            return HttpStatusCode.valueOf(504);
        }

        if (error instanceof org.springframework.web.server.ResponseStatusException rse) {
            log.error("🔐 ResponseStatusException → {}", rse.getStatusCode());
            return rse.getStatusCode();
        }

        // ✅ 4. IllegalArgumentException
        if (error instanceof IllegalArgumentException) {
            Throwable root = error;
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            String msg = root.getMessage();
            log.error("🔐 IllegalArgumentException: root.msg={}", msg);

            if (msg != null) {
                String lowerMsg = msg.toLowerCase();
                if (lowerMsg.contains("issuer") || lowerMsg.contains("jwt") ||
                        lowerMsg.contains("configuration") || lowerMsg.contains("keycloak") ||
                        lowerMsg.contains("openid")) {
                    log.error("🔐 JWT-related → 401");
                    return HttpStatusCode.valueOf(401);
                }
            }
            log.error("🔐 IllegalArgumentException (non-JWT) → 400");
            return HttpStatusCode.valueOf(400);
        }

        // ✅ 5. Дефолт
        log.error("⚠️ UNMAPPED exception → 500: {} - {}", errorClassName, error.getMessage(), error);
        return HttpStatusCode.valueOf(500);
    }

    private String determineMessage(Throwable error, HttpStatusCode status) {
        if (error instanceof NotFoundException) return "Upstream service not found";
        if (error instanceof java.util.concurrent.TimeoutException) return "Upstream service timeout";
        if (error instanceof java.net.ConnectException) return "Upstream service unavailable";
        if (error instanceof ResponseStatusException rse)
            return rse.getReason() != null ? rse.getReason() : status.toString();
        return "Internal gateway error";
    }

    private Map<String, Object> buildErrorBody(
            ServerWebExchange exchange,
            Throwable error,
            HttpStatusCode status,
            String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", getErrorName(status));
        body.put("message", message);
        body.put("path", exchange.getRequest().getPath().value());
        String traceId = exchange.getRequest().getHeaders().getFirst("X-Trace-Id");
        if (traceId != null) body.put("traceId", traceId);
        return body;
    }

    private String getErrorName(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 429 -> "Too Many Requests";
            case 502 -> "Bad Gateway";
            case 503 -> "Service Unavailable";
            case 504 -> "Gateway Timeout";
            default -> "Internal Server Error";
        };
    }

    /**
     * ✅ Простая сериализация в JSON (без Jackson, чтобы не усложнять)
     */
    private String toJson(Map<String, Object> map) {
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (!first) json.append(",");
            first = false;
            String key = entry.getKey();
            Object value = entry.getValue();
            json.append("\"").append(escapeJson(key)).append("\":");
            if (value instanceof String) {
                json.append("\"").append(escapeJson((String) value)).append("\"");
            } else if (value instanceof Number || value instanceof Boolean) {
                json.append(value);
            } else {
                json.append("\"").append(escapeJson(String.valueOf(value))).append("\"");
            }
        }
        json.append("}");
        return json.toString();
    }

    private String escapeJson(String str) {
        if (str == null) return "";
        return str.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private void logError(ServerWebExchange exchange, Throwable error, HttpStatusCode status) {
        String method = exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getPath().value();
        String traceId = exchange.getRequest().getHeaders().getFirst("X-Trace-Id");
        if (status.value() >= 500) {
            log.error("Gateway Error [{}] {}{} | traceId={} | cause={}",
                    status.value(), method, path, traceId, error.getMessage(), error);
        } else {
            log.warn("Gateway Client Error [{}] {}{} | traceId={} | cause={}",
                    status.value(), method, path, traceId, error.getMessage());
        }
    }
}