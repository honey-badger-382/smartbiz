package com.smartbiz.service;

import com.smartbiz.entity.Business;
import com.smartbiz.entity.Inventory;
import com.smartbiz.entity.InventoryAdjustment;
import com.smartbiz.entity.Product;
import com.smartbiz.entity.Purchase;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.InventoryAdjustmentRepository;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.ProductRepository;
import com.smartbiz.repository.PurchaseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
public class PurchaseService {

    public record PurchaseRequest(
            Long productId,
            LocalDate purchaseDate,
            Integer quantity,
            BigDecimal unitBuyingPrice,
            String supplierNote
    ) {}

    public record PurchaseResponse(
            Long id,
            Long businessId,
            Long productId,
            String productName,
            LocalDate purchaseDate,
            Integer quantity,
            BigDecimal unitBuyingPrice,
            BigDecimal totalCost,
            String supplierNote,
            Integer updatedStock,
            Instant createdAt
    ) {}

    private final PurchaseRepository purchaseRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryAdjustmentRepository adjustmentRepository;
    private final BusinessService businessService;

    public PurchaseService(
            PurchaseRepository purchaseRepository,
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            InventoryAdjustmentRepository adjustmentRepository,
            BusinessService businessService
    ) {
        this.purchaseRepository = purchaseRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.businessService = businessService;
    }

    @Transactional
    public PurchaseResponse recordPurchase(String ownerEmail, Long businessId, PurchaseRequest req) {
        if (req.productId() == null) {
            throw new IllegalArgumentException("Product ID is required");
        }
        if (req.quantity() == null || req.quantity() <= 0) {
            throw new IllegalArgumentException("Purchase quantity must be greater than 0");
        }
        if (req.unitBuyingPrice() == null || req.unitBuyingPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Unit buying price must be zero or positive");
        }

        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Product product = productRepository.findByIdAndBusinessId(req.productId(), business.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id " + req.productId() + " in business " + business.getId()
                ));

        BigDecimal totalCost = req.unitBuyingPrice()
                .multiply(BigDecimal.valueOf(req.quantity()))
                .setScale(2, RoundingMode.HALF_UP);

        Purchase purchase = new Purchase();
        purchase.setBusiness(business);
        purchase.setProduct(product);
        purchase.setPurchaseDate(req.purchaseDate() != null ? req.purchaseDate() : LocalDate.now());
        purchase.setQuantity(req.quantity());
        purchase.setUnitBuyingPrice(req.unitBuyingPrice().setScale(2, RoundingMode.HALF_UP));
        purchase.setTotalCost(totalCost);
        purchase.setSupplierNote(req.supplierNote() != null && !req.supplierNote().isBlank()
                ? req.supplierNote().trim() : null);

        Purchase saved = purchaseRepository.saveAndFlush(purchase);

        Inventory inventory = inventoryRepository.findByBusinessIdAndProductIdForUpdate(business.getId(), product.getId())
                .orElseGet(() -> {
                    Inventory created = new Inventory();
                    created.setBusiness(business);
                    created.setProduct(product);
                    created.setQuantity(0);
                    created.setMinStockQuantity(0);
                    return created;
                });
        int prevQty = inventory.getQuantity() != null ? inventory.getQuantity() : 0;
        int newQty = prevQty + req.quantity();
        inventory.setQuantity(newQty);
        inventoryRepository.saveAndFlush(inventory);

        product.setCostPrice(req.unitBuyingPrice().setScale(2, RoundingMode.HALF_UP));
        productRepository.save(product);

        InventoryAdjustment adj = new InventoryAdjustment();
        adj.setBusiness(business);
        adj.setProduct(product);
        adj.setPreviousQuantity(prevQty);
        adj.setAdjustmentChange(req.quantity());
        adj.setNewQuantity(newQty);
        adj.setReason("Stock purchase #" + saved.getId());
        adjustmentRepository.save(adj);

        return new PurchaseResponse(
                saved.getId(),
                business.getId(),
                product.getId(),
                product.getName(),
                saved.getPurchaseDate(),
                saved.getQuantity(),
                saved.getUnitBuyingPrice(),
                saved.getTotalCost(),
                saved.getSupplierNote(),
                newQty,
                saved.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<PurchaseResponse> listPurchases(String ownerEmail, Long businessId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        return purchaseRepository.findAllByBusinessIdOrderByPurchaseDateDescIdDesc(business.getId())
                .stream()
                .map(p -> new PurchaseResponse(
                        p.getId(),
                        business.getId(),
                        p.getProduct().getId(),
                        p.getProduct().getName(),
                        p.getPurchaseDate(),
                        p.getQuantity(),
                        p.getUnitBuyingPrice(),
                        p.getTotalCost(),
                        p.getSupplierNote(),
                        null,
                        p.getCreatedAt()
                ))
                .toList();
    }
}
