package com.messenger.gateway.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import reactor.core.publisher.Mono;

@Configuration
@Slf4j
public class KeyResolverConfig {

    @Bean
    public KeyResolver userKeyResolver() {
        return exchange ->
                ReactiveSecurityContextHolder.getContext()
                        .map(ctx -> {
                            Object principal = ctx.getAuthentication().getPrincipal();
                            if (principal instanceof Jwt jwt) {
                                String userId = jwt.getSubject();
                                if (userId != null) {
                                    log.debug("🔐 Rate limit key: user:{}", userId);
                                    return "user:" + userId;
                                }
                            }
                            String ip = exchange.getRequest().getRemoteAddress() != null
                                    ? exchange.getRequest().getRemoteAddress().getAddress().getHostAddress()
                                    : "unknown";
                            log.debug("🔐 Rate limit key (fallback): ip:{}", ip);
                            return "ip:" + ip;
                        })
                        .onErrorResume(e -> {
                            log.warn("⚠️ Could not extract user for rate limiting, using anonymous", e);
                            return Mono.just("anonymous");
                        });
    }
}