package com.smartbiz.service;

import com.smartbiz.dto.ProductRequest;
import com.smartbiz.dto.ProductResponse;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.BusinessType;
import com.smartbiz.entity.Inventory;
import com.smartbiz.entity.Product;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final BusinessService businessService;
    private final InventoryRepository inventoryRepository;

    public ProductService(
            ProductRepository productRepository,
            BusinessService businessService,
            InventoryRepository inventoryRepository
    ) {
        this.productRepository = productRepository;
        this.businessService = businessService;
        this.inventoryRepository = inventoryRepository;
    }

    @Transactional
    public ProductResponse create(String ownerEmail, Long businessId, ProductRequest req) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Product product = new Product();
        product.setBusiness(business);
        product.setActive(true);
        applyFields(product, business, req, null);
        Product saved = productRepository.saveAndFlush(product);

        int initialStock = req.stockQuantity() != null ? req.stockQuantity() : 0;
        Inventory inventory = new Inventory();
        inventory.setBusiness(business);
        inventory.setProduct(saved);
        inventory.setQuantity(initialStock);
        inventoryRepository.saveAndFlush(inventory);

        return ProductResponse.from(saved, initialStock);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> listForBusiness(
            String ownerEmail,
            Long businessId,
            Boolean active,
            String category
    ) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        List<Product> products = (active == null)
                ? productRepository.findAllByBusinessIdOrderByCreatedAtDesc(business.getId())
                : productRepository.findAllByBusinessIdAndActiveOrderByCreatedAtDesc(business.getId(), active);

        Map<Long, Integer> stockByProductId = inventoryRepository.findAllByBusinessId(business.getId())
                .stream()
                .collect(Collectors.toMap(
                        inv -> inv.getProduct().getId(),
                        Inventory::getQuantity,
                        (a, b) -> a
                ));

        String categoryFilter = trimOrNull(category);
        return products.stream()
                .filter(p -> categoryFilter == null || p.getCategory().equalsIgnoreCase(categoryFilter))
                .map(p -> ProductResponse.from(p, stockByProductId.getOrDefault(p.getId(), 0)))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse getForBusiness(String ownerEmail, Long businessId, Long productId) {
        Product product = loadOwnedProduct(ownerEmail, businessId, productId);
        return ProductResponse.from(product, loadStockQuantity(businessId, product.getId()));
    }

    @Transactional
    public ProductResponse update(String ownerEmail, Long businessId, Long productId, ProductRequest req) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Product product = loadProductInBusiness(business.getId(), productId);
        applyFields(product, business, req, productId);
        Product saved = productRepository.saveAndFlush(product);

        int stockQuantity;
        if (req.stockQuantity() != null) {
            stockQuantity = upsertStock(business, saved, req.stockQuantity());
        } else {
            stockQuantity = loadStockQuantity(business.getId(), saved.getId());
        }
        return ProductResponse.from(saved, stockQuantity);
    }

    @Transactional
    public ProductResponse updateStock(String ownerEmail, Long businessId, Long productId, int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("Stock quantity must be 0 or greater");
        }
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Product product = loadProductInBusiness(business.getId(), productId);
        int updated = upsertStock(business, product, quantity);
        return ProductResponse.from(product, updated);
    }

    @Transactional
    public ProductResponse deactivate(String ownerEmail, Long businessId, Long productId) {
        Product product = loadOwnedProduct(ownerEmail, businessId, productId);
        product.setActive(false);
        Product saved = productRepository.saveAndFlush(product);
        return ProductResponse.from(saved, loadStockQuantity(businessId, saved.getId()));
    }

    @Transactional
    public ProductResponse activate(String ownerEmail, Long businessId, Long productId) {
        Product product = loadOwnedProduct(ownerEmail, businessId, productId);
        product.setActive(true);
        Product saved = productRepository.saveAndFlush(product);
        return ProductResponse.from(saved, loadStockQuantity(businessId, saved.getId()));
    }

    private int upsertStock(Business business, Product product, int quantity) {
        Inventory inventory = inventoryRepository.findByBusinessIdAndProductId(business.getId(), product.getId())
                .orElseGet(() -> {
                    Inventory created = new Inventory();
                    created.setBusiness(business);
                    created.setProduct(product);
                    return created;
                });
        inventory.setQuantity(quantity);
        inventoryRepository.saveAndFlush(inventory);
        return quantity;
    }

    private int loadStockQuantity(Long businessId, Long productId) {
        return inventoryRepository.findByBusinessIdAndProductId(businessId, productId)
                .map(Inventory::getQuantity)
                .orElse(0);
    }

    private Product loadOwnedProduct(String ownerEmail, Long businessId, Long productId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        return loadProductInBusiness(business.getId(), productId);
    }

    private Product loadProductInBusiness(Long businessId, Long productId) {
        return productRepository.findByIdAndBusinessId(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id " + productId + " in business " + businessId
                ));
    }

    private void applyFields(Product target, Business business, ProductRequest req, Long existingProductId) {
        String trimmedName = requireLength(req.name(), 2, 150, "Product name must be between 2 and 150 characters");
        String trimmedCategory = requireLength(req.category(), 2, 80, "Category must be between 2 and 80 characters");
        String trimmedUnit = requireLength(req.unit(), 1, 30, "Unit must be between 1 and 30 characters");

        target.setName(trimmedName);
        target.setCategory(trimmedCategory);
        target.setSellingPrice(req.sellingPrice());
        target.setCostPrice(req.costPrice());
        target.setUnit(trimmedUnit);
        target.setDescription(trimOrNull(req.description()));

        if (business.getBusinessType() == BusinessType.BAKERY) {
            if (hasStationeryFields(req)) {
                throw new IllegalArgumentException(
                        "Stationery fields (sku, brand, packSize, variant) are not applicable to a BAKERY business"
                );
            }
            target.setShelfLifeDays(req.shelfLifeDays());
            target.setPerishable(req.perishable() != null ? req.perishable() : Boolean.TRUE);
            target.setAllergens(trimOrNull(req.allergens()));
            target.setBatchSize(req.batchSize());

            target.setSku(null);
            target.setBrand(null);
            target.setPackSize(null);
            target.setVariant(null);
        } else {
            if (hasBakeryFields(req)) {
                throw new IllegalArgumentException(
                        "Bakery fields (shelfLifeDays, perishable, allergens, batchSize) are not applicable to a STATIONERY business"
                );
            }
            String normalizedSku = trimOrNull(req.sku());
            if (normalizedSku != null) {
                String upperSku = normalizedSku.toUpperCase(Locale.ROOT);
                boolean duplicate = existingProductId == null
                        ? productRepository.existsByBusinessIdAndSkuIgnoreCase(business.getId(), upperSku)
                        : productRepository.existsByBusinessIdAndSkuIgnoreCaseAndIdNot(
                                business.getId(), upperSku, existingProductId);
                if (duplicate) {
                    throw new IllegalArgumentException("A product with SKU '" + upperSku + "' already exists in this business");
                }
                normalizedSku = upperSku;
            }
            target.setSku(normalizedSku);
            target.setBrand(trimOrNull(req.brand()));
            target.setPackSize(req.packSize());
            target.setVariant(trimOrNull(req.variant()));

            target.setShelfLifeDays(null);
            target.setPerishable(null);
            target.setAllergens(null);
            target.setBatchSize(null);
        }
    }

    private boolean hasBakeryFields(ProductRequest req) {
        return req.shelfLifeDays() != null
                || req.perishable() != null
                || trimOrNull(req.allergens()) != null
                || req.batchSize() != null;
    }

    private boolean hasStationeryFields(ProductRequest req) {
        return trimOrNull(req.sku()) != null
                || trimOrNull(req.brand()) != null
                || req.packSize() != null
                || trimOrNull(req.variant()) != null;
    }

    private String requireLength(String raw, int min, int max, String message) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
