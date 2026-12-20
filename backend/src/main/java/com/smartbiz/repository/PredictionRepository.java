package com.smartbiz.repository;

import com.smartbiz.entity.Prediction;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PredictionRepository extends JpaRepository<Prediction, Long> {

    @EntityGraph(attributePaths = "product")
    List<Prediction> findAllByBusinessIdOrderByCreatedAtDescIdDesc(Long businessId);

    @EntityGraph(attributePaths = "product")
    List<Prediction> findAllByBusinessIdAndProductIdOrderByCreatedAtDescIdDesc(Long businessId, Long productId);
}
