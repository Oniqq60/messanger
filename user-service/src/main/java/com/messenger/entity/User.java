package com.messenger.entity;

import com.messenger.converter.IdentityTypeConverter;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class User {

    @Id
    @Column(columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;  //  String → UUID

    @Column(unique = true)
    private String email;

    @Column(unique = true, nullable = false, length = 20)
    private String phone;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "primary_identity_type", nullable = false)
    @Convert(converter = IdentityTypeConverter.class)
    private IdentityType primaryIdentityType;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(unique = true, nullable = false, length = 100)
    private String username;

    private String avatarUrl;
    private String bio;

    @Column(name = "is_verified", nullable = false)
    @Builder.Default
    private Boolean isVerified = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    public enum IdentityType { EMAIL, PHONE }

    public String getPrimaryIdentity() {
        return this.phone != null ? this.phone : this.email;
    }

    public boolean isAccountActive() {
        return Boolean.TRUE.equals(isActive) && deletedAt == null;
    }
}