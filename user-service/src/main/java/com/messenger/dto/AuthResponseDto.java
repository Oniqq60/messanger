package com.messenger.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class AuthResponseDto {

    private String accessToken;      // JWT от Keycloak
    private String refreshToken;     // Наш токен для ротации
    private String userId;
    private String username;
    private long expiresIn;          // секунды
}