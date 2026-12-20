package com.smartbiz.repository;

import com.smartbiz.entity.Purchase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {
    List<Purchase> findAllByBusinessIdOrderByPurchaseDateDescIdDesc(Long businessId);
    List<Purchase> findAllByBusinessIdAndPurchaseDateBetweenOrderByPurchaseDateDescIdDesc(
            Long businessId, LocalDate start, LocalDate end
    );
}
