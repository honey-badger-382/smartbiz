package com.smartbiz.repository;

import com.smartbiz.entity.DailyEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DailyEntryRepository extends JpaRepository<DailyEntry, Long> {
    List<DailyEntry> findAllByBusinessIdOrderByEntryDateDescIdDesc(Long businessId);
    Optional<DailyEntry> findByBusinessIdAndIdempotencyKey(Long businessId, String idempotencyKey);
}
