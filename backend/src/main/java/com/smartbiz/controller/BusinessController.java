package com.smartbiz.controller;

import com.smartbiz.dto.BusinessRequest;
import com.smartbiz.dto.BusinessResponse;
import com.smartbiz.service.BusinessService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/businesses")
public class BusinessController {

    private final BusinessService businessService;

    public BusinessController(BusinessService businessService) {
        this.businessService = businessService;
    }

    @PostMapping
    public ResponseEntity<BusinessResponse> createBusiness(
            @Valid @RequestBody BusinessRequest request,
            Authentication authentication
    ) {
        BusinessResponse created = businessService.create(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<BusinessResponse>> listMyBusinesses(Authentication authentication) {
        return ResponseEntity.ok(businessService.listForOwner(authentication.getName()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BusinessResponse> getBusiness(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(businessService.getForOwner(authentication.getName(), id));
    }

    @PostMapping("/{id}/select")
    public ResponseEntity<BusinessResponse> selectBusiness(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(businessService.getForOwner(authentication.getName(), id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BusinessResponse> updateBusiness(
            @PathVariable Long id,
            @Valid @RequestBody BusinessRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(businessService.update(authentication.getName(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> deleteBusiness(
            @PathVariable Long id,
            Authentication authentication
    ) {
        businessService.delete(authentication.getName(), id);
        return ResponseEntity.ok(Map.of(
                "message", "Business deleted successfully",
                "id", id,
                "timestamp", Instant.now().toString()
        ));
    }
}
