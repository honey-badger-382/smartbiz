package com.smartbiz.service;

import com.smartbiz.dto.InventoryItemResponse;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.Notification;
import com.smartbiz.exception.ResourceNotFoundException;
import com.smartbiz.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Service
public class NotificationService {

    public record NotificationResponse(
            Long id,
            Long businessId,
            String notificationType,
            String severity,
            String title,
            String message,
            LocalDate referenceDate,
            Long productId,
            boolean read,
            Instant createdAt
    ) {
        public static NotificationResponse from(Notification n) {
            return new NotificationResponse(
                    n.getId(),
                    n.getBusiness().getId(),
                    n.getNotificationType(),
                    n.getSeverity(),
                    n.getTitle(),
                    n.getMessage(),
                    n.getReferenceDate(),
                    n.getProductId(),
                    Boolean.TRUE.equals(n.getRead()),
                    n.getCreatedAt()
            );
        }
    }

    public record RefreshSummary(int generatedCount, long unreadCount) {}

    private final NotificationRepository notificationRepository;
    private final BusinessService businessService;
    private final InventoryService inventoryService;

    public NotificationService(
            NotificationRepository notificationRepository,
            BusinessService businessService,
            InventoryService inventoryService
    ) {
        this.notificationRepository = notificationRepository;
        this.businessService = businessService;
        this.inventoryService = inventoryService;
    }

    @Transactional
    public RefreshSummary refreshNotifications(String ownerEmail, Long businessId, LocalDate asOfDate) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        LocalDate today = asOfDate != null ? asOfDate : LocalDate.now();
        int generated = 0;

        List<InventoryItemResponse> items = inventoryService.listInventory(ownerEmail, business.getId());
        for (InventoryItemResponse item : items) {
            if (!item.active()) continue;
            if (item.quantity() <= 0) {
                String key = "OOS:" + item.productId() + ":" + today;
                if (upsert(business, "OUT_OF_STOCK", "CRITICAL",
                        "Out of stock: " + item.productName(),
                        item.productName() + " has 0 units remaining. Restock promptly.",
                        today, item.productId(), key)) {
                    generated++;
                }
            } else if (item.lowStock()) {
                String key = "LOW:" + item.productId() + ":" + today;
                if (upsert(business, "LOW_STOCK", "WARNING",
                        "Low stock: " + item.productName(),
                        item.productName() + " is at " + item.quantity() + " (min: " + item.minStockQuantity() + ").",
                        today, item.productId(), key)) {
                    generated++;
                }
            }
        }

        YearMonth ym = YearMonth.from(today);
        int daysLeft = ym.lengthOfMonth() - today.getDayOfMonth();
        if (daysLeft <= 5) {
            String key = "MONTH_END:" + ym;
            if (upsert(business, "MONTH_END_STOCK_CHECK", "INFO",
                    "Month-end physical stock check reminder",
                    "Month " + ym + " ends in " + daysLeft + " day(s). Verify physical stock counts.",
                    today, null, key)) {
                generated++;
            }
        }

        long unread = notificationRepository.countByBusinessIdAndReadFalse(business.getId());
        return new RefreshSummary(generated, unread);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> listNotifications(String ownerEmail, Long businessId, boolean unreadOnly) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        List<Notification> rows = unreadOnly
                ? notificationRepository.findAllByBusinessIdAndReadFalseOrderByCreatedAtDescIdDesc(business.getId())
                : notificationRepository.findAllByBusinessIdOrderByCreatedAtDescIdDesc(business.getId());
        return rows.stream().map(NotificationResponse::from).toList();
    }

    @Transactional
    public NotificationResponse markRead(String ownerEmail, Long businessId, Long notificationId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        Notification n = notificationRepository.findByIdAndBusinessId(notificationId, business.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        n.setRead(true);
        return NotificationResponse.from(notificationRepository.saveAndFlush(n));
    }

    @Transactional
    public int markAllRead(String ownerEmail, Long businessId) {
        Business business = businessService.loadOwnedBusiness(ownerEmail, businessId);
        List<Notification> unread = notificationRepository.findAllByBusinessIdAndReadFalseOrderByCreatedAtDescIdDesc(business.getId());
        for (Notification n : unread) {
            n.setRead(true);
        }
        notificationRepository.saveAll(unread);
        return unread.size();
    }

    private boolean upsert(
            Business business, String type, String severity,
            String title, String msg, LocalDate refDate, Long productId, String key
    ) {
        if (notificationRepository.findByBusinessIdAndDedupeKey(business.getId(), key).isPresent()) {
            return false;
        }
        Notification n = new Notification();
        n.setBusiness(business);
        n.setNotificationType(type);
        n.setSeverity(severity);
        n.setTitle(title);
        n.setMessage(msg);
        n.setReferenceDate(refDate);
        n.setProductId(productId);
        n.setDedupeKey(key);
        n.setRead(false);
        notificationRepository.save(n);
        return true;
    }
}
