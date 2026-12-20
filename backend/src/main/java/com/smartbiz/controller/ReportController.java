package com.smartbiz.controller;

import com.smartbiz.dto.InventoryItemResponse;
import com.smartbiz.dto.ReportDtos.BakeryPredictionRow;
import com.smartbiz.dto.ReportDtos.BusinessReportsResponse;
import com.smartbiz.dto.ReportDtos.DailySalesRow;
import com.smartbiz.dto.ReportDtos.ProductSalesRow;
import com.smartbiz.service.ReportService;
import com.smartbiz.service.ReportService.DashboardSummary;
import com.smartbiz.service.ReportService.ProfitLossReport;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/businesses/{businessId}/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping
    public ResponseEntity<BusinessReportsResponse> getBusinessReports(
            @PathVariable Long businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                reportService.getBusinessReports(authentication.getName(), businessId, from, to)
        );
    }

    @GetMapping("/daily-sales")
    public ResponseEntity<List<DailySalesRow>> getDailySalesReport(
            @PathVariable Long businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                reportService.getDailySalesReport(authentication.getName(), businessId, from, to)
        );
    }

    @GetMapping("/product-sales")
    public ResponseEntity<List<ProductSalesRow>> getProductSalesReport(
            @PathVariable Long businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                reportService.getProductSalesReport(authentication.getName(), businessId, from, to)
        );
    }

    @GetMapping("/inventory")
    public ResponseEntity<List<InventoryItemResponse>> getInventoryReport(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(reportService.getInventoryReport(authentication.getName(), businessId));
    }

    @GetMapping("/low-stock")
    public ResponseEntity<List<InventoryItemResponse>> getLowStockReport(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(reportService.getLowStockReport(authentication.getName(), businessId));
    }

    @GetMapping("/bakery-predictions")
    public ResponseEntity<List<BakeryPredictionRow>> getBakeryPredictionReport(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                reportService.getBakeryPredictionReport(authentication.getName(), businessId)
        );
    }

    @GetMapping("/profit-loss")
    public ResponseEntity<ProfitLossReport> getMonthlyProfitLoss(
            @PathVariable Long businessId,
            @RequestParam(required = false) String month,
            Authentication authentication
    ) {
        return ResponseEntity.ok(reportService.getMonthlyProfitLoss(authentication.getName(), businessId, month));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardSummary> getDashboardSummary(
            @PathVariable Long businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            Authentication authentication
    ) {
        return ResponseEntity.ok(reportService.getDashboardSummary(authentication.getName(), businessId, asOfDate));
    }
}
