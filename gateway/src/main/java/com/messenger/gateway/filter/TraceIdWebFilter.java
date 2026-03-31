package com.messenger.gateway.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
@Order(1)
@Slf4j
public class TraceIdWebFilter implements WebFilter {

    private static final String TRACE_ID_HEADER = "X-Trace-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        // ✅ FIX: Используем final переменную через тернарный оператор
        final String traceId = getOrGenerateTraceId(exchange);

        log.debug("🔍 Incoming: {} {} | traceId={}",
                exchange.getRequest().getMethod(),
                exchange.getRequest().getPath(),
                traceId);

        return chain.filter(exchange)
                .contextWrite(ctx -> ctx.put("traceId", traceId))
                .doOnSuccess(v ->
                        log.debug("✅ Response: {} | traceId={}",
                                exchange.getResponse().getStatusCode(), traceId)
                )
                .doOnError(e ->
                        log.error("❌ Error: {} | traceId={}", e.getMessage(), traceId, e)
                );
    }

    /**
     * ✅ Вынесли логику в отдельный метод
     */
    private String getOrGenerateTraceId(ServerWebExchange exchange) {
        String traceId = exchange.getRequest().getHeaders().getFirst(TRACE_ID_HEADER);

        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }

        return traceId;
    }
}