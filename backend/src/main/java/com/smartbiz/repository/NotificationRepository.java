package com.smartbiz.repository;

import com.smartbiz.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findAllByBusinessIdOrderByCreatedAtDescIdDesc(Long businessId);
    List<Notification> findAllByBusinessIdAndReadFalseOrderByCreatedAtDescIdDesc(Long businessId);
    Optional<Notification> findByIdAndBusinessId(Long id, Long businessId);
    Optional<Notification> findByBusinessIdAndDedupeKey(Long businessId, String dedupeKey);
    long countByBusinessIdAndReadFalse(Long businessId);
}
