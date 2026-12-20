package com.smartbiz.service;

import com.smartbiz.dto.InventoryAdjustmentResponse;
import com.smartbiz.dto.InventoryItemResponse;
import com.smartbiz.dto.InventorySummaryResponse;
import com.smartbiz.dto.MinStockRequest;
import com.smartbiz.dto.StockAdjustmentRequest;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.Inventory;
import com.smartbiz.entity.InventoryAdjustment;
import com.smartbiz.entity.Product;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.InventoryAdjustmentRepository;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryAdjustmentRepository adjustmentRepository;
    private final ProductRepository productRepository;
    private final BusinessService businessService;

    public InventoryService(
            InventoryRepository inventoryRepository,
            InventoryAdjustmentRepository adjustmentRepository,
            ProductRepository productRepository,
            BusinessService businessService
    ) {
        this.inventoryRepository = inventoryRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.productRepository = productRepository;
        this.businessService = businessService;
    }

    @Transactional(readOnly = true)
    public List<InventoryItemResponse> listInventory(String ownerEmail, Long businessId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        List<Product> products = productRepository.findAllByBusinessIdOrderByCreatedAtDesc(business.getId());
        Map<Long, Inventory> inventoryByProductId = inventoryRepository.findAllByBusinessId(business.getId())
                .stream()
                .collect(Collectors.toMap(inv -> inv.getProduct().getId(), inv -> inv, (a, b) -> a));

        return products.stream()
                .map(product -> InventoryItemResponse.from(product, inventoryByProductId.get(product.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryItemResponse> listLowStock(String ownerEmail, Long businessId) {
        return listInventory(ownerEmail, businessId).stream()
                .filter(InventoryItemResponse::lowStock)
                .toList();
    }

    @Transactional(readOnly = true)
    public InventorySummaryResponse getSummary(String ownerEmail, Long businessId) {
        List<InventoryItemResponse> items = listInventory(ownerEmail, businessId);
        int totalProducts = items.size();
        int activeProducts = (int) items.stream().filter(InventoryItemResponse::active).count();
        int totalUnits = items.stream().mapToInt(InventoryItemResponse::quantity).sum();
        int lowStockCount = (int) items.stream().filter(InventoryItemResponse::lowStock).count();
        int outOfStockCount = (int) items.stream()
                .filter(item -> item.active() && item.quantity() <= 0)
                .count();

        return new InventorySummaryResponse(
                businessId,
                totalProducts,
                activeProducts,
                totalUnits,
                lowStockCount,
                outOfStockCount
        );
    }

    @Transactional
    public InventoryItemResponse adjustStock(
            String ownerEmail,
            Long businessId,
            Long productId,
            StockAdjustmentRequest req
    ) {
        if (req.quantityChange() == 0) {
            throw new IllegalArgumentException("Quantity change must be non-zero");
        }
        String trimmedReason = req.reason() == null ? "" : req.reason().trim();
        if (trimmedReason.length() < 2 || trimmedReason.length() > 255) {
            throw new IllegalArgumentException("Adjustment reason must be between 2 and 255 characters");
        }

        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Product product = loadProductInBusiness(business.getId(), productId);
        Inventory inventory = findOrCreateInventoryForUpdate(business, product);

        int previousQty = inventory.getQuantity() != null ? inventory.getQuantity() : 0;
        int newQty = previousQty + req.quantityChange();
        if (newQty < 0) {
            throw new IllegalArgumentException(
                    "Adjustment would result in negative stock (current: " + previousQty
                            + ", change: " + req.quantityChange() + ")"
            );
        }

        inventory.setQuantity(newQty);
        Inventory savedInventory = inventoryRepository.saveAndFlush(inventory);

        InventoryAdjustment adjustment = new InventoryAdjustment();
        adjustment.setBusiness(business);
        adjustment.setProduct(product);
        adjustment.setPreviousQuantity(previousQty);
        adjustment.setAdjustmentChange(req.quantityChange());
        adjustment.setNewQuantity(newQty);
        adjustment.setReason(trimmedReason);
        adjustmentRepository.saveAndFlush(adjustment);

        return InventoryItemResponse.from(product, savedInventory);
    }

    @Transactional
    public InventoryItemResponse updateMinStock(
            String ownerEmail,
            Long businessId,
            Long productId,
            MinStockRequest req
    ) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Product product = loadProductInBusiness(business.getId(), productId);
        Inventory inventory = findOrCreateInventoryForUpdate(business, product);

        inventory.setMinStockQuantity(req.minStockQuantity());
        Inventory savedInventory = inventoryRepository.saveAndFlush(inventory);
        return InventoryItemResponse.from(product, savedInventory);
    }

    @Transactional(readOnly = true)
    public List<InventoryAdjustmentResponse> listAdjustments(String ownerEmail, Long businessId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        return adjustmentRepository.findAllByBusinessIdOrderByAdjustedAtDescIdDesc(business.getId())
                .stream()
                .map(InventoryAdjustmentResponse::from)
                .toList();
    }

    private Product loadProductInBusiness(Long businessId, Long productId) {
        return productRepository.findByIdAndBusinessId(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id " + productId + " in business " + businessId
                ));
    }

    private Inventory findOrCreateInventoryForUpdate(Business business, Product product) {
        return inventoryRepository.findByBusinessIdAndProductIdForUpdate(business.getId(), product.getId())
                .orElseGet(() -> {
                    Inventory created = new Inventory();
                    created.setBusiness(business);
                    created.setProduct(product);
                    created.setQuantity(0);
                    created.setMinStockQuantity(0);
                    return created;
                });
    }
}
