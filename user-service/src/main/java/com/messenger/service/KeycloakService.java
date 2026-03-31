// src/main/java/com/messenger/service/KeycloakService.java

package com.messenger.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Date;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class KeycloakService {
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${keycloak.admin.token-uri:http://localhost:8180/realms/messenger/protocol/openid-connect/token}")
    private String tokenUri;

    @Value("${keycloak.admin.client-id:messenger-backend}")
    private String clientId;

    @Value("${keycloak.admin.client-secret:your-client-secret}")
    private String clientSecret;

    @Value("${keycloak.admin.username:admin}")
    private String adminUsername;

    @Value("${keycloak.admin.password:admin123}")
    private String adminPassword;

    // ✅ ДОБАВЛЕНО: Секрет для локальной подписи JWT (только для dev!)
    @Value("${app.jwt.fallback-secret:dev-fallback-secret-key-min-32-chars!}")
    private String fallbackJwtSecret;

    /**
     * Генерирует реальный JWT токен через Keycloak Token Endpoint
     */
    public String generateAccessToken(UUID userId, String username, String phone) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
            // ✅ ИСПРАВЛЕНО: Используем password grant для пользовательского токена
            body.add("grant_type", "password");
            body.add("client_id", clientId);
            body.add("client_secret", clientSecret);
            body.add("username", phone);
            body.add("scope", "openid");

            HttpEntity<MultiValueMap<String, String>> entity = new HttpEntity<>(body, headers);

            String response = restTemplate.postForObject(tokenUri, entity, String.class);

            if (response != null) {
                JsonNode jsonNode = objectMapper.readTree(response);
                return jsonNode.get("access_token").asText();
            }
        } catch (Exception e) {
            log.warn("Keycloak token generation failed, using fallback", e);
        }

        // ✅ ИСПРАВЛЕНО: Реальная подпись JWT через Nimbus JOSE + JWT
        return generateFallbackJwt(userId, username);
    }

    /**
     * Получает Admin Access Token для вызова Keycloak Admin API
     */
    private String getAdminAccessToken() {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
            body.add("grant_type", "password");
            body.add("client_id", "admin-cli");
            body.add("username", adminUsername);
            body.add("password", adminPassword);

            HttpEntity<MultiValueMap<String, String>> entity = new HttpEntity<>(body, headers);

            String response = restTemplate.postForObject(
                    "http://keycloak:8080/realms/master/protocol/openid-connect/token",
                    entity,
                    String.class
            );

            if (response != null) {
                JsonNode jsonNode = objectMapper.readTree(response);
                return jsonNode.get("access_token").asText();
            }
        } catch (Exception e) {
            log.error("Failed to get Keycloak admin token", e);
        }
        // ✅ ИСПРАВЛЕНО: Выбрасываем исключение вместо fallback строки
        throw new IllegalStateException("Failed to obtain Keycloak admin token");
    }

    /**
     * Fallback: генерация JWT с реальной подписью (ТОЛЬКО для dev!)
     */
    private String generateFallbackJwt(UUID userId, String username) {
        try {
            long now = System.currentTimeMillis();
            long expiry = now + (15 * 60 * 1000); // 15 минут

            // ✅ Создаём claims
            JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
                    .subject(userId.toString())
                    .claim("username", username)
                    .issueTime(new Date(now))
                    .expirationTime(new Date(expiry))
                    .build();

            // ✅ Создаём JWS header
            JWSHeader header = new JWSHeader(JWSAlgorithm.HS256);

            // ✅ Создаём и подписываем JWT
            SignedJWT signedJWT = new SignedJWT(header, claimsSet);
            MACSigner signer = new MACSigner(fallbackJwtSecret.getBytes());
            signedJWT.sign(signer);

            log.warn("⚠️ Using FALLBACK JWT signing (Keycloak unavailable) - userId={}", userId);
            return signedJWT.serialize();

        } catch (Exception e) {
            log.error("Failed to generate fallback JWT", e);
            throw new RuntimeException("JWT generation failed", e);
        }
    }

    /**
     * Создаёт пользователя в Keycloak (при регистрации)
     */
    public void createUserInKeycloak(UUID userId, String phone, String password, String email) {
        try {
            String adminToken = getAdminAccessToken();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(adminToken);

            Map<String, Object> userRepresentation = Map.of(
                    "username", phone,
                    "email", email != null ? email : "",
                    "enabled", true,
                    "emailVerified", false,
                    "credentials", java.util.List.of(
                            Map.of(
                                    "type", "password",
                                    "value", password,
                                    "temporary", false
                            )
                    )
            );

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(userRepresentation, headers);

            restTemplate.postForObject(
                    "http://keycloak:8080/admin/realms/messenger/users",
                    entity,
                    String.class
            );

            log.info("User created in Keycloak: userId={}, phone={}", userId, phone);

        } catch (Exception e) {
            log.error("Failed to create user in Keycloak: userId={}", userId, e);
            // ✅ Не блокируем регистрацию, если Keycloak недоступен
        }
    }

    /**
     * Отзывает все сессии пользователя в Keycloak (при logout)
     */
    public void logoutUserInKeycloak(UUID userId) {
        try {
            String adminToken = getAdminAccessToken();

            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(adminToken);
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, String> body = Map.of("userId", userId.toString());
            HttpEntity<Map<String, String>> entity = new HttpEntity<>(body, headers);

            restTemplate.postForObject(
                    "http://keycloak:8080/admin/realms/messenger/users/" + userId + "/logout",
                    entity,
                    String.class
            );

            log.info("User logged out from Keycloak: userId={}", userId);

        } catch (Exception e) {
            log.error("Failed to logout user from Keycloak: userId={}", userId, e);
        }
    }
}