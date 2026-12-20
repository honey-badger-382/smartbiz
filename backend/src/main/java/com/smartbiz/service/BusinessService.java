package com.smartbiz.service;

import com.smartbiz.dto.BusinessRequest;
import com.smartbiz.dto.BusinessResponse;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.Notification;
import com.smartbiz.entity.User;
import com.smartbiz.exception.ForbiddenAccessException;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.BusinessRepository;
import com.smartbiz.repository.NotificationRepository;
import com.smartbiz.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@Service
public class BusinessService {

    private final BusinessRepository businessRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;

    public BusinessService(BusinessRepository businessRepository, UserRepository userRepository) {
        this(businessRepository, userRepository, null);
    }

    @Autowired
    public BusinessService(
            BusinessRepository businessRepository,
            UserRepository userRepository,
            NotificationRepository notificationRepository
    ) {
        this.businessRepository = businessRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public BusinessResponse create(String ownerEmail, BusinessRequest req) {
        User owner = findOwner(ownerEmail);
        Business business = new Business();
        business.setOwner(owner);
        applyFields(business, req);
        Business saved = businessRepository.saveAndFlush(business);

        if (notificationRepository != null) {
            Notification welcome = new Notification();
            welcome.setBusiness(saved);
            welcome.setNotificationType("WELCOME");
            welcome.setSeverity("INFO");
            welcome.setTitle("Welcome to SmartBiz!");
            welcome.setMessage("Dear " + owner.getFullName() + ", thank you for registering \""
                    + saved.getName() + "\" with SmartBiz. Wishing you every success with your business.");
            welcome.setReferenceDate(LocalDate.now());
            welcome.setDedupeKey("WELCOME:" + saved.getId());
            welcome.setRead(false);
            notificationRepository.save(welcome);
        }

        return BusinessResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<BusinessResponse> listForOwner(String ownerEmail) {
        User owner = findOwner(ownerEmail);
        return businessRepository.findAllByOwnerIdOrderByCreatedAtDesc(owner.getId())
                .stream()
                .map(BusinessResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public BusinessResponse getForOwner(String ownerEmail, Long businessId) {
        Business business = loadOwnedBusiness(ownerEmail, businessId);
        return BusinessResponse.from(business);
    }

    @Transactional
    public BusinessResponse update(String ownerEmail, Long businessId, BusinessRequest req) {
        Business business = loadOwnedBusiness(ownerEmail, businessId);
        applyFields(business, req);
        return BusinessResponse.from(businessRepository.saveAndFlush(business));
    }

    @Transactional
    public void delete(String ownerEmail, Long businessId) {
        Business business = loadOwnedBusiness(ownerEmail, businessId);
        businessRepository.delete(business);
    }

    private User findOwner(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmail(normalized)
                .orElseThrow(() -> new UsernameNotFoundException("Owner account not found"));
    }

    @Transactional(readOnly = true)
    public Business loadOwnedBusiness(String ownerEmail, Long businessId) {
        User owner = findOwner(ownerEmail);
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found with id: " + businessId));

        if (!business.getOwner().getId().equals(owner.getId())) {
            throw new ForbiddenAccessException("You do not have permission to access this business");
        }
        return business;
    }

    private void applyFields(Business target, BusinessRequest req) {
        String trimmedName = req.name() == null ? "" : req.name().trim();
        if (trimmedName.length() < 2 || trimmedName.length() > 120) {
            throw new IllegalArgumentException("Business name must be between 2 and 120 characters");
        }
        target.setName(trimmedName);
        target.setBusinessType(req.businessType());
        target.setDescription(trimOrNull(req.description()));
        target.setAddress(trimOrNull(req.address()));
        target.setPhone(trimOrNull(req.phone()));

        if (req.shopName() != null) target.setShopName(trimOrNull(req.shopName()));
        if (req.ownerName() != null) target.setOwnerName(trimOrNull(req.ownerName()));
        if (req.contactNumber() != null) target.setContactNumber(trimOrNull(req.contactNumber()));
        if (req.localArea() != null) target.setLocalArea(trimOrNull(req.localArea()));
        if (req.district() != null) target.setDistrict(trimOrNull(req.district()));
        if (req.state() != null) target.setState(trimOrNull(req.state()));
        if (req.pinCode() != null) target.setPinCode(trimOrNull(req.pinCode()));
        if (req.openingTime() != null) target.setOpeningTime(trimOrNull(req.openingTime()));
        if (req.closingTime() != null) target.setClosingTime(trimOrNull(req.closingTime()));
        if (req.shopImage() != null) target.setShopImage(req.shopImage().isBlank() ? null : req.shopImage());
        if (req.currency() != null && !req.currency().isBlank()) {
            target.setCurrency(req.currency().trim().toUpperCase(Locale.ROOT));
        }
        if (req.safetyStockPct() != null) {
            target.setSafetyStockPct(req.safetyStockPct());
        }
        if (req.investmentAmount() != null) {
            target.setInvestmentAmount(req.investmentAmount());
        }
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
