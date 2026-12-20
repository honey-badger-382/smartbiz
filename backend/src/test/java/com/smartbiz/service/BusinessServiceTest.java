package com.smartbiz.service;

import com.smartbiz.dto.BusinessRequest;
import com.smartbiz.dto.BusinessResponse;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.BusinessType;
import com.smartbiz.entity.User;
import com.smartbiz.exception.ForbiddenAccessException;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.BusinessRepository;
import com.smartbiz.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BusinessServiceTest {

    @Mock
    private BusinessRepository businessRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private BusinessService businessService;

    private User ownerOne;
    private User ownerTwo;

    @BeforeEach
    void setUp() {
        ownerOne = new User();
        ownerOne.setId(1L);
        ownerOne.setFullName("Owner One");
        ownerOne.setEmail("owner1@smartbiz.com");
        ownerOne.setRole("OWNER");

        ownerTwo = new User();
        ownerTwo.setId(2L);
        ownerTwo.setFullName("Owner Two");
        ownerTwo.setEmail("owner2@smartbiz.com");
        ownerTwo.setRole("OWNER");
    }

    @Test
    void createSupportsMultipleBusinessesForOwnerAndComputesDashboardRoutes() {
        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(ownerOne));
        when(businessRepository.saveAndFlush(any(Business.class))).thenAnswer(inv -> {
            Business b = inv.getArgument(0);
            b.setId(b.getBusinessType() == BusinessType.BAKERY ? 10L : 11L);
            return b;
        });

        BusinessResponse bakery = businessService.create(
                "owner1@smartbiz.com",
                new BusinessRequest("  Sunrise Bakery  ", BusinessType.BAKERY, "  Fresh bread  ", "12 Main St", "555-0100")
        );
        BusinessResponse stationery = businessService.create(
                "owner1@smartbiz.com",
                new BusinessRequest("PaperHub", BusinessType.STATIONERY, "", "45 Oak Ave", null)
        );

        assertThat(bakery.id()).isEqualTo(10L);
        assertThat(bakery.ownerId()).isEqualTo(1L);
        assertThat(bakery.name()).isEqualTo("Sunrise Bakery");
        assertThat(bakery.businessType()).isEqualTo(BusinessType.BAKERY);
        assertThat(bakery.description()).isEqualTo("Fresh bread");
        assertThat(bakery.dashboardRoute()).isEqualTo("/dashboard/bakery/10");

        assertThat(stationery.id()).isEqualTo(11L);
        assertThat(stationery.businessType()).isEqualTo(BusinessType.STATIONERY);
        assertThat(stationery.description()).isNull();
        assertThat(stationery.dashboardRoute()).isEqualTo("/dashboard/stationery/11");
    }

    @Test
    void createRejectsNameShorterThanTwoCharactersAfterTrimming() {
        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(ownerOne));

        assertThatThrownBy(() -> businessService.create(
                "owner1@smartbiz.com",
                new BusinessRequest(" A ", BusinessType.BAKERY, null, null, null)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between 2 and 120");
    }

    @Test
    void listForOwnerReturnsOnlyLoggedInOwnersBusinesses() {
        Business b1 = makeBusiness(10L, ownerOne, "Sunrise Bakery", BusinessType.BAKERY);
        Business b2 = makeBusiness(11L, ownerOne, "PaperHub", BusinessType.STATIONERY);

        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(ownerOne));
        when(businessRepository.findAllByOwnerIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(b2, b1));

        List<BusinessResponse> results = businessService.listForOwner("OWNER1@smartbiz.com");
        assertThat(results).hasSize(2);
        assertThat(results).extracting(BusinessResponse::id).containsExactly(11L, 10L);
    }

    @Test
    void getUpdateDeleteRejectAccessToAnotherOwnersBusiness() {
        Business ownerOneBusiness = makeBusiness(10L, ownerOne, "Sunrise Bakery", BusinessType.BAKERY);
        when(userRepository.findByEmail("owner2@smartbiz.com")).thenReturn(Optional.of(ownerTwo));
        when(businessRepository.findById(10L)).thenReturn(Optional.of(ownerOneBusiness));

        assertThatThrownBy(() -> businessService.getForOwner("owner2@smartbiz.com", 10L))
                .isInstanceOf(ForbiddenAccessException.class);

        assertThatThrownBy(() -> businessService.update(
                "owner2@smartbiz.com",
                10L,
                new BusinessRequest("Hijacked", BusinessType.STATIONERY, null, null, null)
        )).isInstanceOf(ForbiddenAccessException.class);

        assertThatThrownBy(() -> businessService.delete("owner2@smartbiz.com", 10L))
                .isInstanceOf(ForbiddenAccessException.class);
    }

    @Test
    void getForOwnerThrowsNotFoundWhenMissing() {
        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(ownerOne));
        when(businessRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> businessService.getForOwner("owner1@smartbiz.com", 999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteSucceedsForOwner() {
        Business ownerOneBusiness = makeBusiness(10L, ownerOne, "Sunrise Bakery", BusinessType.BAKERY);
        when(userRepository.findByEmail("owner1@smartbiz.com")).thenReturn(Optional.of(ownerOne));
        when(businessRepository.findById(10L)).thenReturn(Optional.of(ownerOneBusiness));

        businessService.delete("owner1@smartbiz.com", 10L);

        verify(businessRepository).delete(ownerOneBusiness);
    }

    private Business makeBusiness(Long id, User owner, String name, BusinessType type) {
        Business b = new Business();
        b.setId(id);
        b.setOwner(owner);
        b.setName(name);
        b.setBusinessType(type);
        return b;
    }
}
