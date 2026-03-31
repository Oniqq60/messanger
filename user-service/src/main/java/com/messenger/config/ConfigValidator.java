package com.messenger.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;

@Component
@RequiredArgsConstructor
@Slf4j
public class ConfigValidator {

    private final AppProperties appProperties;
    private final DatabaseProperties databaseProperties;

    @PostConstruct
    public void validate() {
        log.info("🔍 Validating application configuration...");

        // Валидация URL
        validateUri(appProperties.getSecurity().getJwkSetUri(), "JWK Set URI");
        validateUri(appProperties.getSecurity().getJwtIssuerUri(), "JWT Issuer URI");
        validateUri(databaseProperties.getUrl(), "Database URL");

        // Валидация секретов (не пустые ли)
        if (databaseProperties.getPassword().isBlank()) {
            throw new IllegalStateException("Database password cannot be empty!");
        }

        // Валидация TTL
        if (appProperties.getSecurity().getAccessTokenTtlMinutes() < 5) {
            log.warn("⚠️ Access token TTL is very short (< 5 minutes)");
        }

        // ✅ Валидация кэша
        if (appProperties.getCache().getProfileTtl().isZero()) {
            log.warn("⚠️ Profile cache TTL is zero - caching disabled");
        }

        log.info("✅ Configuration validation passed");
    }

    private void validateUri(String uriString, String name) {
        try {
            URI uri = new URI(uriString);
            if (uri.getScheme() == null) {
                throw new IllegalStateException(name + " must have a scheme (http/https/jdbc)");
            }
        } catch (URISyntaxException e) {
            throw new IllegalStateException(name + " is not a valid URI: " + uriString, e);
        }
    }
}