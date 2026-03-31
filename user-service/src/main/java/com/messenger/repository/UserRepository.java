package com.messenger.repository;

import com.messenger.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {  // ✅ String → UUID

    Optional<User> findByPhone(String phone);
    Optional<User> findByUsername(String username);
    boolean existsByPhoneOrEmail(String phone, String email);
    boolean existsByPhone(String phone);
    boolean existsByEmail(String email);

    Optional<User> findByIdAndIsActiveTrueAndDeletedAtIsNull(UUID id);
    Optional<User> findByPhoneAndIsActiveTrueAndDeletedAtIsNull(String phone);
}