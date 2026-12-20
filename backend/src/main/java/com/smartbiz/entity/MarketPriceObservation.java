package com.smartbiz.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "market_price_observations",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_mkt_obs_key",
                columnNames = {"observed_date", "product_code", "market_name", "area"}
        )
)
public class MarketPriceObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "observed_date", nullable = false)
    private LocalDate observedDate;

    @Column(name = "product_code", nullable = false, length = 64)
    private String productCode;

    @Column(name = "product_name", nullable = false, length = 200)
    private String productName;

    @Column(name = "market_name", nullable = false, length = 150)
    private String marketName;

    @Column(nullable = false, length = 120)
    private String area;

    @Column(name = "market_buying_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal marketBuyingPrice;

    @Column(name = "market_selling_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal marketSellingPrice;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public LocalDate getObservedDate() { return observedDate; }
    public void setObservedDate(LocalDate observedDate) { this.observedDate = observedDate; }
    public String getProductCode() { return productCode; }
    public void setProductCode(String productCode) { this.productCode = productCode; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public String getMarketName() { return marketName; }
    public void setMarketName(String marketName) { this.marketName = marketName; }
    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }
    public BigDecimal getMarketBuyingPrice() { return marketBuyingPrice; }
    public void setMarketBuyingPrice(BigDecimal marketBuyingPrice) { this.marketBuyingPrice = marketBuyingPrice; }
    public BigDecimal getMarketSellingPrice() { return marketSellingPrice; }
    public void setMarketSellingPrice(BigDecimal marketSellingPrice) { this.marketSellingPrice = marketSellingPrice; }
    public Instant getCreatedAt() { return createdAt; }
}
