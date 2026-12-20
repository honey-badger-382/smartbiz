package com.smartbiz.controller;

import com.smartbiz.dto.ProductRequest;
import com.smartbiz.dto.ProductResponse;
import com.smartbiz.dto.StockUpdateRequest;
import com.smartbiz.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/businesses/{businessId}/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping
    public ResponseEntity<ProductResponse> createProduct(
            @PathVariable Long businessId,
            @Valid @RequestBody ProductRequest request,
            Authentication authentication
    ) {
        ProductResponse created = productService.create(authentication.getName(), businessId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<ProductResponse>> listProducts(
            @PathVariable Long businessId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String category,
            Authentication authentication
    ) {
        return ResponseEntity.ok(productService.listForBusiness(authentication.getName(), businessId, active, category));
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ProductResponse> getProduct(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(productService.getForBusiness(authentication.getName(), businessId, productId));
    }

    @PutMapping("/{productId}")
    public ResponseEntity<ProductResponse> updateProduct(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            @Valid @RequestBody ProductRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(productService.update(authentication.getName(), businessId, productId, request));
    }

    @PatchMapping("/{productId}/deactivate")
    public ResponseEntity<ProductResponse> deactivateProduct(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(productService.deactivate(authentication.getName(), businessId, productId));
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<ProductResponse> softDeleteProduct(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(productService.deactivate(authentication.getName(), businessId, productId));
    }

    @PatchMapping("/{productId}/activate")
    public ResponseEntity<ProductResponse> activateProduct(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(productService.activate(authentication.getName(), businessId, productId));
    }

    @PatchMapping("/{productId}/stock")
    public ResponseEntity<ProductResponse> updateProductStock(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            @Valid @RequestBody StockUpdateRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                productService.updateStock(authentication.getName(), businessId, productId, request.stockQuantity())
        );
    }
}
