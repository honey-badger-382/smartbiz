package com.smartbiz.service;

import com.smartbiz.entity.Business;
import com.smartbiz.entity.DailyEntry;
import com.smartbiz.entity.Expense;
import com.smartbiz.entity.Inventory;
import com.smartbiz.entity.PaymentMethod;
import com.smartbiz.entity.Product;
import com.smartbiz.entity.Sale;
import com.smartbiz.entity.SaleItem;
import com.smartbiz.exception.InsufficientStockException;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.DailyEntryRepository;
import com.smartbiz.repository.ExpenseRepository;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.ProductRepository;
import com.smartbiz.repository.SaleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DailyUpdateService {

    public record DailySaleLine(Long productId, Integer quantity, BigDecimal unitPrice) {}
    public record DailyExpenseLine(String category, BigDecimal amount, String notes) {}

    public record DailyUpdateRequest(
            LocalDate entryDate,
            List<DailySaleLine> salesItems,
            List<DailyExpenseLine> expenses,
            PaymentMethod paymentMethod,
            String notes,
            String idempotencyKey
    ) {}

    public record DailyUpdateResponse(
            Long id,
            Long businessId,
            LocalDate entryDate,
            Long saleId,
            BigDecimal totalSalesAmount,
            BigDecimal totalExpensesAmount,
            Integer itemsCount,
            Integer expensesCount,
            String notes,
            Instant createdAt
    ) {
        public static DailyUpdateResponse from(DailyEntry d) {
            return new DailyUpdateResponse(
                    d.getId(),
                    d.getBusiness().getId(),
                    d.getEntryDate(),
                    d.getSaleId(),
                    d.getTotalSalesAmount(),
                    d.getTotalExpensesAmount(),
                    d.getItemsCount(),
                    d.getExpensesCount(),
                    d.getNotes(),
                    d.getCreatedAt()
            );
        }
    }

    private final DailyEntryRepository dailyEntryRepository;
    private final SaleRepository saleRepository;
    private final ExpenseRepository expenseRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final BusinessService businessService;

    public DailyUpdateService(
            DailyEntryRepository dailyEntryRepository,
            SaleRepository saleRepository,
            ExpenseRepository expenseRepository,
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            BusinessService businessService
    ) {
        this.dailyEntryRepository = dailyEntryRepository;
        this.saleRepository = saleRepository;
        this.expenseRepository = expenseRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.businessService = businessService;
    }

    @Transactional
    public DailyUpdateResponse recordDailyUpdate(String ownerEmail, Long businessId, DailyUpdateRequest req) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        if (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            var existing = dailyEntryRepository.findByBusinessIdAndIdempotencyKey(business.getId(), req.idempotencyKey().trim());
            if (existing.isPresent()) {
                return DailyUpdateResponse.from(existing.get());
            }
        }

        LocalDate entryDate = req.entryDate() != null ? req.entryDate() : LocalDate.now();
        List<DailySaleLine> salesItems = req.salesItems() != null ? req.salesItems() : List.of();
        List<DailyExpenseLine> expenseLines = req.expenses() != null ? req.expenses() : List.of();

        if (salesItems.isEmpty() && expenseLines.isEmpty()) {
            throw new IllegalArgumentException("Enter at least one product sale or expense for the daily update");
        }

        Long createdSaleId = null;
        BigDecimal totalSalesAmount = BigDecimal.ZERO;
        int totalItemsCount = 0;

        if (!salesItems.isEmpty()) {
            // Merge duplicate product rows within the same submission to prevent double deduction
            Map<Long, DailySaleLine> merged = new LinkedHashMap<>();
            for (DailySaleLine line : salesItems) {
                if (line.productId() == null || line.quantity() == null || line.quantity() <= 0) {
                    throw new IllegalArgumentException("Each sold product must have a valid product and quantity > 0");
                }
                merged.merge(line.productId(), line, (a, b) -> new DailySaleLine(
                        a.productId(),
                        a.quantity() + b.quantity(),
                        b.unitPrice() != null ? b.unitPrice() : a.unitPrice()
                ));
            }

            Sale sale = new Sale();
            sale.setBusiness(business);
            sale.setSaleDate(entryDate);
            sale.setSoldAt(entryDate.atTime(12, 0).toInstant(ZoneOffset.UTC));
            sale.setPaymentMethod(req.paymentMethod() != null ? req.paymentMethod() : PaymentMethod.CASH);
            sale.setNotes(req.notes() != null && !req.notes().isBlank() ? "Daily Update: " + req.notes().trim() : "Daily Update");

            for (DailySaleLine line : merged.values()) {
                Product product = productRepository.findByIdAndBusinessId(line.productId(), business.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + line.productId()));
                if (!Boolean.TRUE.equals(product.getActive())) {
                    throw new IllegalArgumentException("Product '" + product.getName() + "' is inactive");
                }
                Inventory inv = inventoryRepository.findByBusinessIdAndProductIdForUpdate(business.getId(), product.getId())
                        .orElse(null);
                int avail = inv != null && inv.getQuantity() != null ? inv.getQuantity() : 0;
                if (avail < line.quantity()) {
                    throw new InsufficientStockException(
                            "Insufficient stock for '" + product.getName() + "': requested " + line.quantity() + ", available " + avail
                    );
                }
                inv.setQuantity(avail - line.quantity());
                inventoryRepository.save(inv);

                BigDecimal unitPrice = line.unitPrice() != null && line.unitPrice().compareTo(BigDecimal.ZERO) >= 0
                        ? line.unitPrice().setScale(2, RoundingMode.HALF_UP)
                        : product.getSellingPrice();
                BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(line.quantity())).setScale(2, RoundingMode.HALF_UP);

                SaleItem item = new SaleItem();
                item.setProduct(product);
                item.setProductName(product.getName());
                item.setUnit(product.getUnit());
                item.setUnitPrice(unitPrice);
                item.setQuantity(line.quantity());
                item.setLineTotal(lineTotal);
                sale.addItem(item);

                totalSalesAmount = totalSalesAmount.add(lineTotal);
                totalItemsCount += line.quantity();
            }

            sale.setTotalAmount(totalSalesAmount.setScale(2, RoundingMode.HALF_UP));
            Sale savedSale = saleRepository.saveAndFlush(sale);
            createdSaleId = savedSale.getId();
        }

        BigDecimal totalExpensesAmount = BigDecimal.ZERO;
        int expCount = 0;
        for (DailyExpenseLine expLine : expenseLines) {
            if (expLine.category() == null || expLine.category().isBlank() || expLine.amount() == null || expLine.amount().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Each daily expense requires a category and non-negative amount");
            }
            Expense exp = new Expense();
            exp.setBusiness(business);
            exp.setExpenseDate(entryDate);
            exp.setCategory(expLine.category().trim());
            BigDecimal amt = expLine.amount().setScale(2, RoundingMode.HALF_UP);
            exp.setAmount(amt);
            exp.setNotes(expLine.notes() != null && !expLine.notes().isBlank() ? expLine.notes().trim() : "Daily Update expense");
            exp.setDeleted(false);
            expenseRepository.save(exp);

            totalExpensesAmount = totalExpensesAmount.add(amt);
            expCount++;
        }

        DailyEntry entry = new DailyEntry();
        entry.setBusiness(business);
        entry.setEntryDate(entryDate);
        entry.setSaleId(createdSaleId);
        entry.setTotalSalesAmount(totalSalesAmount.setScale(2, RoundingMode.HALF_UP));
        entry.setTotalExpensesAmount(totalExpensesAmount.setScale(2, RoundingMode.HALF_UP));
        entry.setItemsCount(totalItemsCount);
        entry.setExpensesCount(expCount);
        entry.setNotes(req.notes() != null && !req.notes().isBlank() ? req.notes().trim() : null);
        entry.setIdempotencyKey(req.idempotencyKey() != null && !req.idempotencyKey().isBlank() ? req.idempotencyKey().trim() : null);

        return DailyUpdateResponse.from(dailyEntryRepository.saveAndFlush(entry));
    }

    @Transactional(readOnly = true)
    public List<DailyUpdateResponse> listDailyUpdates(String ownerEmail, Long businessId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        return dailyEntryRepository.findAllByBusinessIdOrderByEntryDateDescIdDesc(business.getId())
                .stream()
                .map(DailyUpdateResponse::from)
                .toList();
    }
}
