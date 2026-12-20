package com.smartbiz.controller;

import com.smartbiz.service.ExpenseService;
import com.smartbiz.service.ExpenseService.ExpenseRequest;
import com.smartbiz.service.ExpenseService.ExpenseResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/businesses/{businessId}/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @GetMapping
    public ResponseEntity<List<ExpenseResponse>> listExpenses(
            @PathVariable Long businessId,
            @RequestParam(defaultValue = "false") boolean includeDeleted,
            Authentication authentication
    ) {
        return ResponseEntity.ok(expenseService.listExpenses(authentication.getName(), businessId, includeDeleted));
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> createExpense(
            @PathVariable Long businessId,
            @RequestBody ExpenseRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(expenseService.createExpense(authentication.getName(), businessId, request));
    }

    @PutMapping("/{expenseId}")
    public ResponseEntity<ExpenseResponse> updateExpense(
            @PathVariable Long businessId,
            @PathVariable Long expenseId,
            @RequestBody ExpenseRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(expenseService.updateExpense(authentication.getName(), businessId, expenseId, request));
    }

    @DeleteMapping("/{expenseId}")
    public ResponseEntity<ExpenseResponse> softDeleteExpense(
            @PathVariable Long businessId,
            @PathVariable Long expenseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(expenseService.softDeleteExpense(authentication.getName(), businessId, expenseId));
    }

    @PostMapping("/{expenseId}/restore")
    public ResponseEntity<ExpenseResponse> restoreExpense(
            @PathVariable Long businessId,
            @PathVariable Long expenseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(expenseService.restoreExpense(authentication.getName(), businessId, expenseId));
    }
}
