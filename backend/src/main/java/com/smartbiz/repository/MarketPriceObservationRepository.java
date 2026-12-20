package com.smartbiz.repository;

import com.smartbiz.entity.MarketPriceObservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MarketPriceObservationRepository extends JpaRepository<MarketPriceObservation, Long> {
    List<MarketPriceObservation> findAllByOrderByObservedDateDescIdDesc();
    List<MarketPriceObservation> findAllByProductCodeIgnoreCaseOrderByObservedDateDescIdDesc(String productCode);
    Optional<MarketPriceObservation> findByObservedDateAndProductCodeAndMarketNameAndArea(
            LocalDate observedDate, String productCode, String marketName, String area
    );
}
