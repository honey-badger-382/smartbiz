package com.smartbiz.repository;

import com.smartbiz.entity.Expense;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {
    List<Expense> findAllByBusinessIdAndDeletedFalseOrderByExpenseDateDescIdDesc(Long businessId);
    List<Expense> findAllByBusinessIdOrderByExpenseDateDescIdDesc(Long businessId);
    List<Expense> findAllByBusinessIdAndDeletedFalseAndExpenseDateBetweenOrderByExpenseDateDescIdDesc(
            Long businessId, LocalDate start, LocalDate end
    );
    Optional<Expense> findByIdAndBusinessId(Long id, Long businessId);
}
