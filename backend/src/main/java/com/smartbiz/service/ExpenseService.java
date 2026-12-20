package com.smartbiz.service;

import com.smartbiz.entity.Business;
import com.smartbiz.entity.Expense;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.ExpenseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
public class ExpenseService {

    public record ExpenseRequest(
            LocalDate expenseDate,
            String category,
            BigDecimal amount,
            String notes
    ) {}

    public record ExpenseResponse(
            Long id,
            Long businessId,
            LocalDate expenseDate,
            String category,
            BigDecimal amount,
            String notes,
            boolean deleted,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static ExpenseResponse from(Expense e) {
            return new ExpenseResponse(
                    e.getId(),
                    e.getBusiness().getId(),
                    e.getExpenseDate(),
                    e.getCategory(),
                    e.getAmount(),
                    e.getNotes(),
                    Boolean.TRUE.equals(e.getDeleted()),
                    e.getCreatedAt(),
                    e.getUpdatedAt()
            );
        }
    }

    private final ExpenseRepository expenseRepository;
    private final BusinessService businessService;

    public ExpenseService(ExpenseRepository expenseRepository, BusinessService businessService) {
        this.expenseRepository = expenseRepository;
        this.businessService = businessService;
    }

    @Transactional
    public ExpenseResponse createExpense(String ownerEmail, Long businessId, ExpenseRequest req) {
        if (req.category() == null || req.category().isBlank()) {
            throw new IllegalArgumentException("Expense category is required");
        }
        if (req.amount() == null || req.amount().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Expense amount must be zero or positive");
        }
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Expense expense = new Expense();
        expense.setBusiness(business);
        expense.setExpenseDate(req.expenseDate() != null ? req.expenseDate() : LocalDate.now());
        expense.setCategory(req.category().trim());
        expense.setAmount(req.amount().setScale(2, RoundingMode.HALF_UP));
        expense.setNotes(req.notes() != null && !req.notes().isBlank() ? req.notes().trim() : null);
        expense.setDeleted(false);
        return ExpenseResponse.from(expenseRepository.saveAndFlush(expense));
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> listExpenses(String ownerEmail, Long businessId, boolean includeDeleted) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        List<Expense> rows = includeDeleted
                ? expenseRepository.findAllByBusinessIdOrderByExpenseDateDescIdDesc(business.getId())
                : expenseRepository.findAllByBusinessIdAndDeletedFalseOrderByExpenseDateDescIdDesc(business.getId());
        return rows.stream().map(ExpenseResponse::from).toList();
    }

    @Transactional
    public ExpenseResponse updateExpense(String ownerEmail, Long businessId, Long expenseId, ExpenseRequest req) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Expense expense = expenseRepository.findByIdAndBusinessId(expenseId, business.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found with id " + expenseId));
        if (req.expenseDate() != null) expense.setExpenseDate(req.expenseDate());
        if (req.category() != null && !req.category().isBlank()) expense.setCategory(req.category().trim());
        if (req.amount() != null) {
            if (req.amount().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Expense amount must be zero or positive");
            }
            expense.setAmount(req.amount().setScale(2, RoundingMode.HALF_UP));
        }
        if (req.notes() != null) expense.setNotes(req.notes().isBlank() ? null : req.notes().trim());
        return ExpenseResponse.from(expenseRepository.saveAndFlush(expense));
    }

    @Transactional
    public ExpenseResponse softDeleteExpense(String ownerEmail, Long businessId, Long expenseId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Expense expense = expenseRepository.findByIdAndBusinessId(expenseId, business.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found with id " + expenseId));
        expense.setDeleted(true);
        return ExpenseResponse.from(expenseRepository.saveAndFlush(expense));
    }

    @Transactional
    public ExpenseResponse restoreExpense(String ownerEmail, Long businessId, Long expenseId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Expense expense = expenseRepository.findByIdAndBusinessId(expenseId, business.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found with id " + expenseId));
        expense.setDeleted(false);
        return ExpenseResponse.from(expenseRepository.saveAndFlush(expense));
    }
}
