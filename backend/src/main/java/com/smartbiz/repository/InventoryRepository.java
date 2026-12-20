package com.smartbiz.repository;

import com.smartbiz.entity.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    List<Inventory> findAllByBusinessId(Long businessId);

    Optional<Inventory> findByBusinessIdAndProductId(Long businessId, Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.business.id = :businessId AND i.product.id = :productId")
    Optional<Inventory> findByBusinessIdAndProductIdForUpdate(
            @Param("businessId") Long businessId,
            @Param("productId") Long productId
    );
}
