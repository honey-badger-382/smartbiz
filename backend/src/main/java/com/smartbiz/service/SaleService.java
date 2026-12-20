package com.smartbiz.service;

import com.smartbiz.dto.SaleItemRequest;
import com.smartbiz.dto.SaleRequest;
import com.smartbiz.dto.SaleResponse;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.Inventory;
import com.smartbiz.entity.PaymentMethod;
import com.smartbiz.entity.Product;
import com.smartbiz.entity.Sale;
import com.smartbiz.entity.SaleItem;
import com.smartbiz.exception.InsufficientStockException;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.ProductRepository;
import com.smartbiz.repository.SaleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SaleService {

    private final SaleRepository saleRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final BusinessService businessService;

    public SaleService(
            SaleRepository saleRepository,
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            BusinessService businessService
    ) {
        this.saleRepository = saleRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.businessService = businessService;
    }

    @Transactional
    public SaleResponse createSale(String ownerEmail, Long businessId, SaleRequest req) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);

        Map<Long, Integer> quantitiesByProductId = new LinkedHashMap<>();
        for (SaleItemRequest item : req.items()) {
            quantitiesByProductId.merge(item.productId(), item.quantity(), Integer::sum);
        }

        Sale sale = new Sale();
        sale.setBusiness(business);
        sale.setCustomerName(trimOrNull(req.customerName()));
        sale.setPaymentMethod(req.paymentMethod() != null ? req.paymentMethod() : PaymentMethod.CASH);
        sale.setNotes(trimOrNull(req.notes()));

        BigDecimal totalAmount = BigDecimal.ZERO;

        for (Map.Entry<Long, Integer> entry : quantitiesByProductId.entrySet()) {
            Long productId = entry.getKey();
            int qty = entry.getValue();

            Product product = productRepository.findByIdAndBusinessId(productId, business.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product not found with id " + productId + " in business " + business.getId()
                    ));

            if (!Boolean.TRUE.equals(product.getActive())) {
                throw new IllegalArgumentException(
                        "Product '" + product.getName() + "' is deactivated and cannot be sold"
                );
            }

            Inventory inventory = inventoryRepository
                    .findByBusinessIdAndProductIdForUpdate(business.getId(), product.getId())
                    .orElse(null);

            int available = inventory != null && inventory.getQuantity() != null ? inventory.getQuantity() : 0;
            if (available < qty) {
                throw new InsufficientStockException(
                        "Insufficient stock for '" + product.getName()
                                + "': requested " + qty + ", available " + available
                );
            }

            inventory.setQuantity(available - qty);
            inventoryRepository.save(inventory);

            BigDecimal unitPrice = product.getSellingPrice();
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(qty));

            SaleItem saleItem = new SaleItem();
            saleItem.setProduct(product);
            saleItem.setProductName(product.getName());
            saleItem.setUnit(product.getUnit());
            saleItem.setUnitPrice(unitPrice);
            saleItem.setQuantity(qty);
            saleItem.setLineTotal(lineTotal);
            sale.addItem(saleItem);

            totalAmount = totalAmount.add(lineTotal);
        }

        sale.setTotalAmount(totalAmount);
        Sale saved = saleRepository.saveAndFlush(sale);
        return SaleResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<SaleResponse> listSalesForBusiness(String ownerEmail, Long businessId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        return saleRepository.findAllByBusinessIdOrderBySoldAtDescIdDesc(business.getId())
                .stream()
                .map(SaleResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public SaleResponse getSaleForBusiness(String ownerEmail, Long businessId, Long saleId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Sale sale = saleRepository.findWithItemsByIdAndBusinessId(saleId, business.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Sale not found with id " + saleId + " in business " + business.getId()
                ));
        return SaleResponse.from(sale);
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
