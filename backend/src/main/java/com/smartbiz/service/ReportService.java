package com.smartbiz.service;

import com.smartbiz.dto.InventoryItemResponse;
import com.smartbiz.dto.ReportDtos.BakeryPredictionRow;
import com.smartbiz.dto.ReportDtos.BusinessReportsResponse;
import com.smartbiz.dto.ReportDtos.DailySalesRow;
import com.smartbiz.dto.ReportDtos.ProductSalesRow;
import com.smartbiz.dto.ReportDtos.SalesSummary;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.BusinessType;
import com.smartbiz.entity.Expense;
import com.smartbiz.entity.Purchase;
import com.smartbiz.entity.Sale;
import com.smartbiz.entity.SaleItem;
import com.smartbiz.repository.ExpenseRepository;
import com.smartbiz.repository.NotificationRepository;
import com.smartbiz.repository.PredictionRepository;
import com.smartbiz.repository.PurchaseRepository;
import com.smartbiz.repository.SaleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class ReportService {

    public record ProfitLossReport(
            String month,
            String currency,
            BigDecimal salesRevenue,
            BigDecimal cogs,
            BigDecimal grossProfit,
            BigDecimal operatingExpenses,
            Map<String, BigDecimal> expensesByCategory,
            BigDecimal netProfit,
            BigDecimal totalPurchasesOutflow,
            BigDecimal profitMarginPct,
            boolean isLoss
    ) {}

    public record MonthlyProfitPoint(
            String month,
            BigDecimal revenue,
            BigDecimal expenses,
            BigDecimal cogs,
            BigDecimal netProfit
    ) {}

    public record DashboardSummary(
            Long businessId,
            String businessName,
            BusinessType businessType,
            String currency,
            LocalDate asOfDate,
            BigDecimal todaySales,
            BigDecimal previousDaySales,
            BigDecimal totalSales,
            BigDecimal totalExpenses,
            BigDecimal netProfit,
            BigDecimal monthSales,
            BigDecimal monthExpenses,
            BigDecimal monthNetProfit,
            int remainingInventoryUnits,
            int activeProductsCount,
            int lowStockCount,
            int outOfStockCount,
            long unreadNotificationsCount,
            List<MonthlyProfitPoint> monthlyProfitSeries
    ) {}

    private final BusinessService businessService;
    private final SaleRepository saleRepository;
    private final InventoryService inventoryService;
    private final PredictionRepository predictionRepository;
    private final ExpenseRepository expenseRepository;
    private final PurchaseRepository purchaseRepository;
    private final NotificationRepository notificationRepository;

    public ReportService(
            BusinessService businessService,
            SaleRepository saleRepository,
            InventoryService inventoryService,
            PredictionRepository predictionRepository,
            ExpenseRepository expenseRepository,
            PurchaseRepository purchaseRepository,
            NotificationRepository notificationRepository
    ) {
        this.businessService = businessService;
        this.saleRepository = saleRepository;
        this.inventoryService = inventoryService;
        this.predictionRepository = predictionRepository;
        this.expenseRepository = expenseRepository;
        this.purchaseRepository = purchaseRepository;
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    public BusinessReportsResponse getBusinessReports(
            String ownerEmail,
            Long businessId,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        List<Sale> sales = loadFilteredSales(business.getId(), fromDate, toDate);

        SalesSummary salesSummary = computeSalesSummary(sales);
        List<DailySalesRow> dailySales = computeDailySales(sales);
        List<ProductSalesRow> productSales = computeProductSales(sales);

        List<InventoryItemResponse> inventory = inventoryService.listInventory(ownerEmail, business.getId());
        List<InventoryItemResponse> lowStockItems = inventory.stream()
                .filter(InventoryItemResponse::lowStock)
                .toList();

        boolean isBakery = business.getBusinessType() == BusinessType.BAKERY;
        List<BakeryPredictionRow> bakeryPredictions = isBakery
                ? loadBakeryPredictionRows(business.getId())
                : List.of();

        return new BusinessReportsResponse(
                business.getId(),
                business.getName(),
                business.getBusinessType(),
                salesSummary,
                dailySales,
                productSales,
                inventory,
                lowStockItems,
                isBakery,
                bakeryPredictions
        );
    }

    @Transactional(readOnly = true)
    public List<DailySalesRow> getDailySalesReport(
            String ownerEmail,
            Long businessId,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        return computeDailySales(loadFilteredSales(business.getId(), fromDate, toDate));
    }

    @Transactional(readOnly = true)
    public List<ProductSalesRow> getProductSalesReport(
            String ownerEmail,
            Long businessId,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        return computeProductSales(loadFilteredSales(business.getId(), fromDate, toDate));
    }

    @Transactional(readOnly = true)
    public List<InventoryItemResponse> getInventoryReport(String ownerEmail, Long businessId) {
        return inventoryService.listInventory(ownerEmail, businessId);
    }

    @Transactional(readOnly = true)
    public List<InventoryItemResponse> getLowStockReport(String ownerEmail, Long businessId) {
        return inventoryService.listLowStock(ownerEmail, businessId);
    }

    @Transactional(readOnly = true)
    public List<BakeryPredictionRow> getBakeryPredictionReport(String ownerEmail, Long businessId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        if (business.getBusinessType() != BusinessType.BAKERY) {
            throw new IllegalArgumentException(
                    "Predicted demand report is available exclusively for BAKERY businesses"
            );
        }
        return loadBakeryPredictionRows(business.getId());
    }

    @Transactional(readOnly = true)
    public ProfitLossReport getMonthlyProfitLoss(String ownerEmail, Long businessId, String monthStr) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        YearMonth ym = (monthStr == null || monthStr.isBlank()) ? YearMonth.now() : YearMonth.parse(monthStr.trim());
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<Sale> sales = loadFilteredSales(business.getId(), start, end);
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal cogs = BigDecimal.ZERO;
        for (Sale s : sales) {
            revenue = revenue.add(s.getTotalAmount());
            for (SaleItem it : s.getItems()) {
                BigDecimal cost = it.getProduct().getCostPrice() != null ? it.getProduct().getCostPrice() : BigDecimal.ZERO;
                cogs = cogs.add(cost.multiply(BigDecimal.valueOf(it.getQuantity())));
            }
        }

        List<Expense> expenses = expenseRepository.findAllByBusinessIdAndDeletedFalseAndExpenseDateBetweenOrderByExpenseDateDescIdDesc(
                business.getId(), start, end
        );
        Map<String, BigDecimal> byCat = new LinkedHashMap<>();
        BigDecimal opex = BigDecimal.ZERO;
        for (Expense e : expenses) {
            opex = opex.add(e.getAmount());
            byCat.merge(e.getCategory(), e.getAmount(), BigDecimal::add);
        }

        List<Purchase> purchases = purchaseRepository.findAllByBusinessIdAndPurchaseDateBetweenOrderByPurchaseDateDescIdDesc(
                business.getId(), start, end
        );
        BigDecimal purchasesOutflow = BigDecimal.ZERO;
        for (Purchase p : purchases) {
            purchasesOutflow = purchasesOutflow.add(p.getTotalCost());
        }

        revenue = revenue.setScale(2, RoundingMode.HALF_UP);
        cogs = cogs.setScale(2, RoundingMode.HALF_UP);
        opex = opex.setScale(2, RoundingMode.HALF_UP);
        BigDecimal gp = revenue.subtract(cogs).setScale(2, RoundingMode.HALF_UP);
        BigDecimal net = gp.subtract(opex).setScale(2, RoundingMode.HALF_UP);
        BigDecimal margin = revenue.compareTo(BigDecimal.ZERO) > 0
                ? net.multiply(BigDecimal.valueOf(100)).divide(revenue, 2, RoundingMode.HALF_UP)
                : null;

        return new ProfitLossReport(
                ym.toString(),
                business.getCurrency() != null ? business.getCurrency() : "INR",
                revenue,
                cogs,
                gp,
                opex,
                byCat,
                net,
                purchasesOutflow.setScale(2, RoundingMode.HALF_UP),
                margin,
                net.compareTo(BigDecimal.ZERO) < 0
        );
    }

    @Transactional(readOnly = true)
    public DashboardSummary getDashboardSummary(String ownerEmail, Long businessId, LocalDate asOfDate) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        LocalDate today = asOfDate != null ? asOfDate : LocalDate.now();
        LocalDate yesterday = today.minusDays(1);

        List<Sale> allSales = saleRepository.findAllByBusinessIdOrderBySoldAtDescIdDesc(business.getId());
        BigDecimal todaySales = BigDecimal.ZERO;
        BigDecimal prevDaySales = BigDecimal.ZERO;
        BigDecimal totalSales = BigDecimal.ZERO;
        BigDecimal totalCogs = BigDecimal.ZERO;

        for (Sale s : allSales) {
            totalSales = totalSales.add(s.getTotalAmount());
            LocalDate sd = resolveSaleDate(s);
            if (sd.equals(today)) todaySales = todaySales.add(s.getTotalAmount());
            if (sd.equals(yesterday)) prevDaySales = prevDaySales.add(s.getTotalAmount());
            for (SaleItem it : s.getItems()) {
                BigDecimal cost = it.getProduct().getCostPrice() != null ? it.getProduct().getCostPrice() : BigDecimal.ZERO;
                totalCogs = totalCogs.add(cost.multiply(BigDecimal.valueOf(it.getQuantity())));
            }
        }

        List<Expense> allExpenses = expenseRepository.findAllByBusinessIdAndDeletedFalseOrderByExpenseDateDescIdDesc(business.getId());
        BigDecimal totalExpenses = allExpenses.stream().map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal netProfit = totalSales.subtract(totalCogs).subtract(totalExpenses);

        YearMonth currentYm = YearMonth.from(today);
        ProfitLossReport monthPnl = getMonthlyProfitLoss(ownerEmail, business.getId(), currentYm.toString());

        List<MonthlyProfitPoint> series = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = currentYm.minusMonths(i);
            ProfitLossReport mPnl = getMonthlyProfitLoss(ownerEmail, business.getId(), ym.toString());
            series.add(new MonthlyProfitPoint(
                    ym.toString(),
                    mPnl.salesRevenue(),
                    mPnl.operatingExpenses(),
                    mPnl.cogs(),
                    mPnl.netProfit()
            ));
        }

        var invSummary = inventoryService.getSummary(ownerEmail, business.getId());
        long unreadNotifs = notificationRepository.countByBusinessIdAndReadFalse(business.getId());

        return new DashboardSummary(
                business.getId(),
                business.getName(),
                business.getBusinessType(),
                business.getCurrency() != null ? business.getCurrency() : "INR",
                today,
                todaySales.setScale(2, RoundingMode.HALF_UP),
                prevDaySales.setScale(2, RoundingMode.HALF_UP),
                totalSales.setScale(2, RoundingMode.HALF_UP),
                totalExpenses.setScale(2, RoundingMode.HALF_UP),
                netProfit.setScale(2, RoundingMode.HALF_UP),
                monthPnl.salesRevenue(),
                monthPnl.operatingExpenses(),
                monthPnl.netProfit(),
                invSummary.totalUnitsInStock(),
                invSummary.activeProducts(),
                invSummary.lowStockCount(),
                invSummary.outOfStockCount(),
                unreadNotifs,
                series
        );
    }

    private LocalDate resolveSaleDate(Sale sale) {
        if (sale.getSaleDate() != null) {
            return sale.getSaleDate();
        }
        return sale.getSoldAt().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private List<Sale> loadFilteredSales(Long businessId, LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("'from' date must not be after 'to' date");
        }
        return saleRepository.findAllByBusinessIdOrderBySoldAtDescIdDesc(businessId)
                .stream()
                .filter(sale -> {
                    LocalDate saleDate = resolveSaleDate(sale);
                    if (fromDate != null && saleDate.isBefore(fromDate)) {
                        return false;
                    }
                    return toDate == null || !saleDate.isAfter(toDate);
                })
                .toList();
    }

    private SalesSummary computeSalesSummary(List<Sale> sales) {
        long totalOrders = sales.size();
        int totalUnitsSold = 0;
        BigDecimal totalRevenue = BigDecimal.ZERO;

        for (Sale sale : sales) {
            totalRevenue = totalRevenue.add(sale.getTotalAmount());
            for (SaleItem item : sale.getItems()) {
                totalUnitsSold += item.getQuantity();
            }
        }

        BigDecimal averageOrderValue = totalOrders > 0
                ? totalRevenue.divide(BigDecimal.valueOf(totalOrders), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        return new SalesSummary(
                totalOrders,
                totalUnitsSold,
                totalRevenue.setScale(2, RoundingMode.HALF_UP),
                averageOrderValue
        );
    }

    private List<DailySalesRow> computeDailySales(List<Sale> sales) {
        Map<LocalDate, DailyAccumulator> byDate = new TreeMap<>();
        for (Sale sale : sales) {
            LocalDate date = resolveSaleDate(sale);
            DailyAccumulator acc = byDate.computeIfAbsent(date, ignored -> new DailyAccumulator());
            acc.orderCount += 1;
            acc.totalRevenue = acc.totalRevenue.add(sale.getTotalAmount());
            for (SaleItem item : sale.getItems()) {
                acc.unitsSold += item.getQuantity();
            }
        }

        return byDate.entrySet().stream()
                .map(entry -> new DailySalesRow(
                        entry.getKey(),
                        entry.getValue().orderCount,
                        entry.getValue().unitsSold,
                        entry.getValue().totalRevenue.setScale(2, RoundingMode.HALF_UP)
                ))
                .toList();
    }

    private List<ProductSalesRow> computeProductSales(List<Sale> sales) {
        Map<Long, ProductAccumulator> byProduct = new LinkedHashMap<>();
        for (Sale sale : sales) {
            for (SaleItem item : sale.getItems()) {
                Long productId = item.getProduct().getId();
                ProductAccumulator acc = byProduct.computeIfAbsent(
                        productId,
                        ignored -> new ProductAccumulator(
                                productId,
                                item.getProductName(),
                                item.getProduct().getCategory(),
                                item.getUnit()
                        )
                );
                acc.unitsSold += item.getQuantity();
                acc.totalRevenue = acc.totalRevenue.add(item.getLineTotal());
            }
        }

        return byProduct.values().stream()
                .map(acc -> new ProductSalesRow(
                        acc.productId,
                        acc.productName,
                        acc.category,
                        acc.unit,
                        acc.unitsSold,
                        acc.totalRevenue.setScale(2, RoundingMode.HALF_UP)
                ))
                .sorted(Comparator.comparing(ProductSalesRow::totalRevenue).reversed())
                .toList();
    }

    private List<BakeryPredictionRow> loadBakeryPredictionRows(Long businessId) {
        return predictionRepository.findAllByBusinessIdOrderByCreatedAtDescIdDesc(businessId)
                .stream()
                .map(p -> new BakeryPredictionRow(
                        p.getId(),
                        p.getProduct().getId(),
                        p.getProduct().getName(),
                        p.getProduct().getUnit(),
                        p.getTargetDate(),
                        p.getCurrentStock(),
                        p.getPredictedDemand(),
                        p.getRecommendedAdditionalUnits(),
                        p.getModelName(),
                        p.getDataSource(),
                        p.getMae(),
                        p.getCreatedAt()
                ))
                .toList();
    }

    private static final class DailyAccumulator {
        long orderCount = 0;
        int unitsSold = 0;
        BigDecimal totalRevenue = BigDecimal.ZERO;
    }

    private static final class ProductAccumulator {
        final Long productId;
        final String productName;
        final String category;
        final String unit;
        int unitsSold = 0;
        BigDecimal totalRevenue = BigDecimal.ZERO;

        ProductAccumulator(Long productId, String productName, String category, String unit) {
            this.productId = productId;
            this.productName = productName;
            this.category = category;
            this.unit = unit;
        }
    }
}
