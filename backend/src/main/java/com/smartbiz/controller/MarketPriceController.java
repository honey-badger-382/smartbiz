package com.smartbiz.controller;

import com.smartbiz.entity.MarketPriceObservation;
import com.smartbiz.repository.MarketPriceObservationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/market-prices")
public class MarketPriceController {

    public record MarketObsRequest(
            LocalDate observedDate,
            String productCode,
            String productName,
            String marketName,
            String area,
            BigDecimal marketBuyingPrice,
            BigDecimal marketSellingPrice
    ) {}

    private final MarketPriceObservationRepository repository;

    public MarketPriceController(MarketPriceObservationRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public ResponseEntity<List<MarketPriceObservation>> list(
            @RequestParam(required = false) String productCode
    ) {
        if (productCode != null && !productCode.isBlank()) {
            return ResponseEntity.ok(repository.findAllByProductCodeIgnoreCaseOrderByObservedDateDescIdDesc(productCode.trim()));
        }
        return ResponseEntity.ok(repository.findAllByOrderByObservedDateDescIdDesc());
    }

    @PostMapping
    public ResponseEntity<MarketPriceObservation> create(@RequestBody MarketObsRequest req) {
        if (req.observedDate() == null || req.productCode() == null || req.productName() == null
                || req.marketName() == null || req.area() == null
                || req.marketBuyingPrice() == null || req.marketSellingPrice() == null) {
            throw new IllegalArgumentException("All market observation fields are required");
        }
        var existing = repository.findByObservedDateAndProductCodeAndMarketNameAndArea(
                req.observedDate(), req.productCode().trim(), req.marketName().trim(), req.area().trim()
        );
        MarketPriceObservation obs = existing.orElseGet(MarketPriceObservation::new);
        obs.setObservedDate(req.observedDate());
        obs.setProductCode(req.productCode().trim());
        obs.setProductName(req.productName().trim());
        obs.setMarketName(req.marketName().trim());
        obs.setArea(req.area().trim());
        obs.setMarketBuyingPrice(req.marketBuyingPrice());
        obs.setMarketSellingPrice(req.marketSellingPrice());
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.saveAndFlush(obs));
    }
}
