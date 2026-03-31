package com.messenger.repository;

import com.messenger.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.UUID;

@Repository
public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {  // ✅ String → UUID
    Page<AuditEvent> findByUserId(UUID userId, Pageable pageable);
    Page<AuditEvent> findByUserIdAndAction(UUID userId, String action, Pageable pageable);
}