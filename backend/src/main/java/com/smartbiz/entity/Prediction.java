package com.smartbiz.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "predictions")
public class Prediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "business_id", nullable = false)
    private Business business;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "target_date", nullable = false)
    private LocalDate targetDate;

    @Column(name = "current_stock", nullable = false)
    private Integer currentStock;

    @Column(name = "predicted_demand", nullable = false)
    private Integer predictedDemand;

    @Column(name = "recommended_additional_units", nullable = false)
    private Integer recommendedAdditionalUnits;

    @Column(name = "recommendation_message", nullable = false, length = 500)
    private String recommendationMessage;

    @Column(name = "model_name", nullable = false, length = 80)
    private String modelName;

    @Column(name = "data_source", nullable = false, length = 30)
    private String dataSource;

    @Column(precision = 10, scale = 4)
    private BigDecimal mae;

    @Column(precision = 10, scale = 4)
    private BigDecimal rmse;

    @Column(name = "baseline_mae", precision = 10, scale = 4)
    private BigDecimal baselineMae;

    @Column(name = "history_days_used", nullable = false)
    private Integer historyDaysUsed = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.historyDaysUsed == null) {
            this.historyDaysUsed = 0;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Business getBusiness() {
        return business;
    }

    public void setBusiness(Business business) {
        this.business = business;
    }

    public Product getProduct() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
    }

    public LocalDate getTargetDate() {
        return targetDate;
    }

    public void setTargetDate(LocalDate targetDate) {
        this.targetDate = targetDate;
    }

    public Integer getCurrentStock() {
        return currentStock;
    }

    public void setCurrentStock(Integer currentStock) {
        this.currentStock = currentStock;
    }

    public Integer getPredictedDemand() {
        return predictedDemand;
    }

    public void setPredictedDemand(Integer predictedDemand) {
        this.predictedDemand = predictedDemand;
    }

    public Integer getRecommendedAdditionalUnits() {
        return recommendedAdditionalUnits;
    }

    public void setRecommendedAdditionalUnits(Integer recommendedAdditionalUnits) {
        this.recommendedAdditionalUnits = recommendedAdditionalUnits;
    }

    public String getRecommendationMessage() {
        return recommendationMessage;
    }

    public void setRecommendationMessage(String recommendationMessage) {
        this.recommendationMessage = recommendationMessage;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getDataSource() {
        return dataSource;
    }

    public void setDataSource(String dataSource) {
        this.dataSource = dataSource;
    }

    public BigDecimal getMae() {
        return mae;
    }

    public void setMae(BigDecimal mae) {
        this.mae = mae;
    }

    public BigDecimal getRmse() {
        return rmse;
    }

    public void setRmse(BigDecimal rmse) {
        this.rmse = rmse;
    }

    public BigDecimal getBaselineMae() {
        return baselineMae;
    }

    public void setBaselineMae(BigDecimal baselineMae) {
        this.baselineMae = baselineMae;
    }

    public Integer getHistoryDaysUsed() {
        return historyDaysUsed;
    }

    public void setHistoryDaysUsed(Integer historyDaysUsed) {
        this.historyDaysUsed = historyDaysUsed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
