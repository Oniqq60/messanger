package com.messenger.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class UserProfileResponseDto {

    private String id;
    private String username;
    private String avatarUrl;
    private String bio;
    private boolean isVerified;
    private Instant createdAt;
    private Instant lastSeenAt;

    // Presence (из Redis, не из БД)
    private PresenceInfo presence;

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class PresenceInfo {
        private boolean online;
        private Instant lastSeen;  // "был в сети 2ч назад"
    }
}