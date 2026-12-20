package com.smartbiz.service;

import com.smartbiz.dto.PredictionRequest;
import com.smartbiz.dto.PredictionResponse;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.BusinessType;
import com.smartbiz.entity.Inventory;
import com.smartbiz.entity.Prediction;
import com.smartbiz.entity.Product;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.PredictionRepository;
import com.smartbiz.repository.ProductRepository;
import com.smartbiz.repository.SaleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

@Service
public class PredictionService {

    private static final String DEFAULT_DISCLAIMER =
            "Demand predictions are statistical estimates based on historical patterns and are not guaranteed.";

    private final PredictionRepository predictionRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final SaleRepository saleRepository;
    private final BusinessService businessService;
    private final AiPredictionClient aiPredictionClient;

    public PredictionService(
            PredictionRepository predictionRepository,
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            SaleRepository saleRepository,
            BusinessService businessService,
            AiPredictionClient aiPredictionClient
    ) {
        this.predictionRepository = predictionRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.saleRepository = saleRepository;
        this.businessService = businessService;
        this.aiPredictionClient = aiPredictionClient;
    }

    @Transactional
    public PredictionResponse predictAndSave(
            String ownerEmail,
            Long businessId,
            Long productId,
            PredictionRequest req
    ) {
        Business business = loadBakeryBusiness(ownerEmail, businessId);
        Product product = productRepository.findByIdAndBusinessId(productId, business.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id " + productId + " in business " + business.getId()
                ));

        int currentStock = inventoryRepository.findByBusinessIdAndProductId(business.getId(), product.getId())
                .map(Inventory::getQuantity)
                .orElse(0);

        LocalDate targetDate = req != null && req.targetDate() != null
                ? req.targetDate()
                : LocalDate.now().plusDays(1);
        boolean useDemoFallback = req != null && Boolean.TRUE.equals(req.useDemoFallback());
        boolean forceRetrain = req != null && Boolean.TRUE.equals(req.forceRetrain());

        List<AiPredictionClient.DailySalePoint> historicalSales = saleRepository
                .findDailyProductSales(business.getId(), product.getId())
                .stream()
                .map(row -> new AiPredictionClient.DailySalePoint(
                        toLocalDate(row[0]),
                        ((Number) row[1]).intValue()
                ))
                .toList();

        AiPredictionClient.AiPredictionResult mlResult = aiPredictionClient.predictBakeryDemand(
                new AiPredictionClient.AiPredictionCommand(
                        business.getId(),
                        product.getId(),
                        product.getName(),
                        currentStock,
                        targetDate,
                        useDemoFallback,
                        forceRetrain,
                        historicalSales
                )
        );

        Prediction prediction = new Prediction();
        prediction.setBusiness(business);
        prediction.setProduct(product);
        prediction.setTargetDate(targetDate);
        prediction.setCurrentStock(currentStock);
        prediction.setPredictedDemand(mlResult.predictedDemand());
        prediction.setRecommendedAdditionalUnits(mlResult.recommendedAdditionalUnits());
        prediction.setRecommendationMessage(mlResult.recommendationMessage());
        prediction.setModelName(mlResult.modelName());
        prediction.setDataSource(mlResult.dataSource());
        prediction.setMae(mlResult.mae());
        prediction.setRmse(mlResult.rmse());
        prediction.setBaselineMae(mlResult.baselineMae());
        prediction.setHistoryDaysUsed(mlResult.historyDaysUsed());

        Prediction saved = predictionRepository.saveAndFlush(prediction);
        String disclaimer = mlResult.disclaimer() != null ? mlResult.disclaimer() : DEFAULT_DISCLAIMER;
        return PredictionResponse.from(saved, disclaimer);
    }

    @Transactional(readOnly = true)
    public List<PredictionResponse> listForBusiness(
            String ownerEmail,
            Long businessId,
            Long productId
    ) {
        Business business = loadBakeryBusiness(ownerEmail, businessId);
        List<Prediction> rows = productId == null
                ? predictionRepository.findAllByBusinessIdOrderByCreatedAtDescIdDesc(business.getId())
                : predictionRepository.findAllByBusinessIdAndProductIdOrderByCreatedAtDescIdDesc(
                        business.getId(), productId);

        return rows.stream()
                .map(p -> PredictionResponse.from(
                        p,
                        "DEMO_SYNTHETIC".equalsIgnoreCase(p.getDataSource())
                                ? "DEMONSTRATION DATA: Not real store sales. " + DEFAULT_DISCLAIMER
                                : DEFAULT_DISCLAIMER
                ))
                .toList();
    }

    private Business loadBakeryBusiness(String ownerEmail, Long businessId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        if (business.getBusinessType() != BusinessType.BAKERY) {
            throw new IllegalArgumentException(
                    "ML stock prediction is available exclusively for BAKERY businesses"
            );
        }
        return business;
    }

    private LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate ld) {
            return ld;
        }
        if (value instanceof Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        return LocalDate.parse(String.valueOf(value));
    }
}
