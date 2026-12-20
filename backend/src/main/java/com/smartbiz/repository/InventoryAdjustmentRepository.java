package com.smartbiz.repository;

import com.smartbiz.entity.InventoryAdjustment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryAdjustmentRepository extends JpaRepository<InventoryAdjustment, Long> {

    @EntityGraph(attributePaths = "product")
    List<InventoryAdjustment> findAllByBusinessIdOrderByAdjustedAtDescIdDesc(Long businessId);
}
