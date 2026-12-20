package com.smartbiz.controller;

import com.smartbiz.entity.Business;
import com.smartbiz.entity.Expense;
import com.smartbiz.entity.Product;
import com.smartbiz.entity.Purchase;
import com.smartbiz.entity.Sale;
import com.smartbiz.entity.SaleItem;
import com.smartbiz.repository.ExpenseRepository;
import com.smartbiz.repository.ProductRepository;
import com.smartbiz.repository.PurchaseRepository;
import com.smartbiz.repository.SaleRepository;
import com.smartbiz.service.BusinessService;
import com.smartbiz.service.ExpenseService;
import com.smartbiz.service.ExpenseService.ExpenseRequest;
import com.smartbiz.service.InventoryService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/businesses/{businessId}/csv")
public class CsvController {

    private final BusinessService businessService;
    private final ProductRepository productRepository;
    private final SaleRepository saleRepository;
    private final PurchaseRepository purchaseRepository;
    private final ExpenseRepository expenseRepository;
    private final InventoryService inventoryService;
    private final ExpenseService expenseService;

    public CsvController(
            BusinessService businessService,
            ProductRepository productRepository,
            SaleRepository saleRepository,
            PurchaseRepository purchaseRepository,
            ExpenseRepository expenseRepository,
            InventoryService inventoryService,
            ExpenseService expenseService
    ) {
        this.businessService = businessService;
        this.productRepository = productRepository;
        this.saleRepository = saleRepository;
        this.purchaseRepository = purchaseRepository;
        this.expenseRepository = expenseRepository;
        this.inventoryService = inventoryService;
        this.expenseService = expenseService;
    }

    @GetMapping("/export/{datasetType}")
    public ResponseEntity<byte[]> exportCsv(
            @PathVariable Long businessId,
            @PathVariable String datasetType,
            Authentication authentication
    ) {
        Business business = businessService.loadOwnedBusiness(authentication.getName(), businessId);
        String ds = datasetType.trim().toLowerCase();
        StringBuilder sb = new StringBuilder();

        switch (ds) {
            case "products" -> {
                sb.append("ID,SKU,Name,Category,Cost_Price,Selling_Price,Unit,Active\n");
                for (Product p : productRepository.findAllByBusinessIdOrderByCreatedAtDesc(business.getId())) {
                    sb.append(p.getId()).append(",")
                            .append(csv(p.getSku() != null ? p.getSku() : "SKU-" + p.getId())).append(",")
                            .append(csv(p.getName())).append(",")
                            .append(csv(p.getCategory())).append(",")
                            .append(p.getCostPrice()).append(",")
                            .append(p.getSellingPrice()).append(",")
                            .append(csv(p.getUnit())).append(",")
                            .append(p.getActive()).append("\n");
                }
            }
            case "sales" -> {
                sb.append("Date,Product_ID,Product_Name,Quantity_Sold,Selling_Price,Total_Sales\n");
                for (Sale s : saleRepository.findAllByBusinessIdOrderBySoldAtDescIdDesc(business.getId())) {
                    String dt = (s.getSaleDate() != null ? s.getSaleDate() : LocalDate.now()).toString();
                    for (SaleItem it : s.getItems()) {
                        sb.append(dt).append(",")
                                .append(it.getProduct().getId()).append(",")
                                .append(csv(it.getProductName())).append(",")
                                .append(it.getQuantity()).append(",")
                                .append(it.getUnitPrice()).append(",")
                                .append(it.getLineTotal()).append("\n");
                    }
                }
            }
            case "purchases" -> {
                sb.append("Purchase_Date,Product_ID,Product_Name,Quantity_Purchased,Buying_Price_Per_Unit,Total_Purchase_Amount\n");
                for (Purchase p : purchaseRepository.findAllByBusinessIdOrderByPurchaseDateDescIdDesc(business.getId())) {
                    sb.append(p.getPurchaseDate()).append(",")
                            .append(p.getProduct().getId()).append(",")
                            .append(csv(p.getProduct().getName())).append(",")
                            .append(p.getQuantity()).append(",")
                            .append(p.getUnitBuyingPrice()).append(",")
                            .append(p.getTotalCost()).append("\n");
                }
            }
            case "expenses" -> {
                sb.append("Date,Expense_Category,Amount,Notes\n");
                for (Expense e : expenseRepository.findAllByBusinessIdAndDeletedFalseOrderByExpenseDateDescIdDesc(business.getId())) {
                    sb.append(e.getExpenseDate()).append(",")
                            .append(csv(e.getCategory())).append(",")
                            .append(e.getAmount()).append(",")
                            .append(csv(e.getNotes())).append("\n");
                }
            }
            case "inventory" -> {
                sb.append("Product_ID,Product_Name,Category,Quantity,Min_Stock_Quantity,Low_Stock\n");
                for (var item : inventoryService.listInventory(authentication.getName(), business.getId())) {
                    sb.append(item.productId()).append(",")
                            .append(csv(item.productName())).append(",")
                            .append(csv(item.category())).append(",")
                            .append(item.quantity()).append(",")
                            .append(item.minStockQuantity()).append(",")
                            .append(item.lowStock()).append("\n");
                }
            }
            default -> throw new IllegalArgumentException("Unsupported CSV export type: " + datasetType);
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + ds + "_export.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/import/expenses")
    public ResponseEntity<Map<String, Object>> importExpensesCsv(
            @PathVariable Long businessId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) throws Exception {
        Business business = businessService.loadOwnedBusiness(authentication.getName(), businessId);
        int imported = 0;
        List<String> errors = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String header = br.readLine();
            if (header == null || !header.toLowerCase().contains("amount")) {
                throw new IllegalArgumentException("CSV must contain Date, Expense_Category, Amount columns");
            }
            String line;
            int rowNum = 1;
            while ((line = br.readLine()) != null) {
                rowNum++;
                if (line.isBlank()) continue;
                String[] cols = line.split(",", -1);
                try {
                    LocalDate dt = LocalDate.parse(cols[0].trim());
                    String cat = cols[1].trim();
                    BigDecimal amt = new BigDecimal(cols[2].trim());
                    String notes = cols.length > 3 ? cols[3].trim() : "Imported CSV";
                    expenseService.createExpense(authentication.getName(), business.getId(), new ExpenseRequest(dt, cat, amt, notes));
                    imported++;
                } catch (Exception ex) {
                    errors.add("Row " + rowNum + ": " + ex.getMessage());
                }
            }
        }
        return ResponseEntity.ok(Map.of("importedRows", imported, "skippedRows", errors.size(), "errors", errors));
    }

    private String csv(String v) {
        if (v == null) return "";
        String s = v.replace("\"", "\"\"");
        return s.contains(",") || s.contains("\"") ? "\"" + s + "\"" : s;
    }
}
