package com.smartbiz.service;

import com.smartbiz.dto.ProductRequest;
import com.smartbiz.dto.ProductResponse;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.BusinessType;
import com.smartbiz.entity.Product;
import com.smartbiz.entity.User;
import com.smartbiz.exception.ForbiddenAccessException;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.BusinessRepository;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.ProductRepository;
import com.smartbiz.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private BusinessRepository businessRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    private ProductService productService;

    private User owner;
    private User otherOwner;
    private Business bakery;
    private Business stationery;

    @BeforeEach
    void setUp() {
        BusinessService businessService = new BusinessService(businessRepository, userRepository);
        productService = new ProductService(productRepository, businessService, inventoryRepository);

        owner = new User();
        owner.setId(1L);
        owner.setEmail("owner1@smartbiz.com");

        otherOwner = new User();
        otherOwner.setId(2L);
        otherOwner.setEmail("other@smartbiz.com");

        bakery = new Business();
        bakery.setId(10L);
        bakery.setOwner(owner);
        bakery.setName("Golden Crust");
        bakery.setBusinessType(BusinessType.BAKERY);

        stationery = new Business();
        stationery.setId(20L);
        stationery.setOwner(owner);
        stationery.setName("PaperHub");
        stationery.setBusinessType(BusinessType.STATIONERY);
    }

    @Test
    void createBakeryProductStoresBakeryFieldsAndDefaultsPerishableTrue() {
        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(owner));
        when(businessRepository.findById(10L)).thenReturn(Optional.of(bakery));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(101L);
            return p;
        });

        ProductRequest req = new ProductRequest(
                "  Sourdough Loaf ",
                " Breads ",
                new BigDecimal("6.50"),
                new BigDecimal("2.25"),
                " loaf ",
                " 24h fermented ",
                3,
                null,
                "Gluten",
                12,
                null, null, null, null
        );

        ProductResponse res = productService.create("owner1@smartbiz.com", 10L, req);

        assertThat(res.id()).isEqualTo(101L);
        assertThat(res.businessId()).isEqualTo(10L);
        assertThat(res.businessType()).isEqualTo(BusinessType.BAKERY);
        assertThat(res.name()).isEqualTo("Sourdough Loaf");
        assertThat(res.profitMargin()).isEqualByComparingTo("4.25");
        assertThat(res.shelfLifeDays()).isEqualTo(3);
        assertThat(res.perishable()).isTrue();
        assertThat(res.allergens()).isEqualTo("Gluten");
        assertThat(res.batchSize()).isEqualTo(12);
        assertThat(res.active()).isTrue();
    }

    @Test
    void createStationeryProductNormalizesSkuAndRejectsDuplicateSku() {
        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(owner));
        when(businessRepository.findById(20L)).thenReturn(Optional.of(stationery));
        when(productRepository.existsByBusinessIdAndSkuIgnoreCase(20L, "PEN-001")).thenReturn(true);

        ProductRequest req = new ProductRequest(
                "Gel Pen",
                "Pens",
                new BigDecimal("2.00"),
                new BigDecimal("0.80"),
                "piece",
                null,
                null, null, null, null,
                "pen-001", "Pilot", 10, "Blue 0.5mm"
        );

        assertThatThrownBy(() -> productService.create("owner1@smartbiz.com", 20L, req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SKU 'PEN-001' already exists");
    }

    @Test
    void rejectsWrongBusinessTypeSpecificFields() {
        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(owner));
        when(businessRepository.findById(10L)).thenReturn(Optional.of(bakery));

        ProductRequest stationeryFieldsOnBakery = new ProductRequest(
                "Croissant", "Pastries", new BigDecimal("3.50"), new BigDecimal("1.20"), "piece",
                null, 2, true, null, 20, "SKU-1", null, null, null
        );

        assertThatThrownBy(() -> productService.create("owner1@smartbiz.com", 10L, stationeryFieldsOnBakery))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Stationery fields");

        when(businessRepository.findById(20L)).thenReturn(Optional.of(stationery));
        ProductRequest bakeryFieldsOnStationery = new ProductRequest(
                "A4 Notebook", "Notebooks", new BigDecimal("5.00"), new BigDecimal("2.00"), "piece",
                null, 5, null, null, null, "NB-A4", "Classmate", 1, "Ruled"
        );

        assertThatThrownBy(() -> productService.create("owner1@smartbiz.com", 20L, bakeryFieldsOnStationery))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Bakery fields");
    }

    @Test
    void deactivateAndActivateUpdateActiveFlagAndVerifyOwnership() {
        Product existing = new Product();
        existing.setId(55L);
        existing.setBusiness(bakery);
        existing.setName("Butter Croissant");
        existing.setCategory("Pastries");
        existing.setSellingPrice(new BigDecimal("3.75"));
        existing.setCostPrice(new BigDecimal("1.10"));
        existing.setUnit("piece");
        existing.setActive(true);

        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(owner));
        when(businessRepository.findById(10L)).thenReturn(Optional.of(bakery));
        when(productRepository.findByIdAndBusinessId(55L, 10L)).thenReturn(Optional.of(existing));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse deactivated = productService.deactivate("owner1@smartbiz.com", 10L, 55L);
        assertThat(deactivated.active()).isFalse();

        ProductResponse reactivated = productService.activate("owner1@smartbiz.com", 10L, 55L);
        assertThat(reactivated.active()).isTrue();
    }

    @Test
    void crossOwnerAndMissingProductAreRejected() {
        when(userRepository.findByEmail("other@smartbiz.com")).thenReturn(Optional.of(otherOwner));
        when(businessRepository.findById(10L)).thenReturn(Optional.of(bakery));

        assertThatThrownBy(() -> productService.listForBusiness("other@smartbiz.com", 10L, null, null))
                .isInstanceOf(ForbiddenAccessException.class);

        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(owner));
        when(productRepository.findByIdAndBusinessId(999L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getForBusiness("owner1@smartbiz.com", 10L, 999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listFiltersByCategoryCaseInsensitively() {
        Product p1 = new Product();
        p1.setId(1L);
        p1.setBusiness(bakery);
        p1.setName("Baguette");
        p1.setCategory("Breads");
        p1.setSellingPrice(new BigDecimal("4.00"));
        p1.setCostPrice(new BigDecimal("1.50"));
        p1.setUnit("loaf");
        p1.setActive(true);

        Product p2 = new Product();
        p2.setId(2L);
        p2.setBusiness(bakery);
        p2.setName("Chocolate Tart");
        p2.setCategory("Pastries");
        p2.setSellingPrice(new BigDecimal("5.50"));
        p2.setCostPrice(new BigDecimal("2.00"));
        p2.setUnit("piece");
        p2.setActive(true);

        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(owner));
        when(businessRepository.findById(10L)).thenReturn(Optional.of(bakery));
        when(productRepository.findAllByBusinessIdAndActiveOrderByCreatedAtDesc(10L, true))
                .thenReturn(List.of(p1, p2));

        List<ProductResponse> filtered = productService.listForBusiness("owner1@smartbiz.com", 10L, true, "breads");
        assertThat(filtered).hasSize(1);
        assertThat(filtered.get(0).name()).isEqualTo("Baguette");
    }
}
