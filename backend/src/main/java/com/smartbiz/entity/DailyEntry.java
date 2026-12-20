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
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "daily_entries",
        uniqueConstraints = @UniqueConstraint(name = "uq_daily_business_idem", columnNames = {"business_id", "idempotency_key"})
)
public class DailyEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "business_id", nullable = false)
    private Business business;

    @Column(name = "entry_date", nullable = false)
    private LocalDate entryDate;

    @Column(name = "sale_id")
    private Long saleId;

    @Column(name = "total_sales_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalSalesAmount = BigDecimal.ZERO;

    @Column(name = "total_expenses_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalExpensesAmount = BigDecimal.ZERO;

    @Column(name = "items_count", nullable = false)
    private Integer itemsCount = 0;

    @Column(name = "expenses_count", nullable = false)
    private Integer expensesCount = 0;

    @Column(length = 500)
    private String notes;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
        if (this.entryDate == null) {
            this.entryDate = LocalDate.now();
        }
    }

    public Long getId() { return id; }
    public Business getBusiness() { return business; }
    public void setBusiness(Business business) { this.business = business; }
    public LocalDate getEntryDate() { return entryDate; }
    public void setEntryDate(LocalDate entryDate) { this.entryDate = entryDate; }
    public Long getSaleId() { return saleId; }
    public void setSaleId(Long saleId) { this.saleId = saleId; }
    public BigDecimal getTotalSalesAmount() { return totalSalesAmount; }
    public void setTotalSalesAmount(BigDecimal totalSalesAmount) { this.totalSalesAmount = totalSalesAmount; }
    public BigDecimal getTotalExpensesAmount() { return totalExpensesAmount; }
    public void setTotalExpensesAmount(BigDecimal totalExpensesAmount) { this.totalExpensesAmount = totalExpensesAmount; }
    public Integer getItemsCount() { return itemsCount; }
    public void setItemsCount(Integer itemsCount) { this.itemsCount = itemsCount; }
    public Integer getExpensesCount() { return expensesCount; }
    public void setExpensesCount(Integer expensesCount) { this.expensesCount = expensesCount; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
}
