package com.smartbiz.controller;

import com.smartbiz.service.NotificationService;
import com.smartbiz.service.NotificationService.NotificationResponse;
import com.smartbiz.service.NotificationService.RefreshSummary;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/businesses/{businessId}/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<List<NotificationResponse>> list(
            @PathVariable Long businessId,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            Authentication authentication
    ) {
        return ResponseEntity.ok(notificationService.listNotifications(authentication.getName(), businessId, unreadOnly));
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshSummary> refresh(
            @PathVariable Long businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            Authentication authentication
    ) {
        return ResponseEntity.ok(notificationService.refreshNotifications(authentication.getName(), businessId, asOfDate));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<NotificationResponse> markRead(
            @PathVariable Long businessId,
            @PathVariable Long notificationId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(notificationService.markRead(authentication.getName(), businessId, notificationId));
    }

    @PostMapping("/read-all")
    public ResponseEntity<Map<String, Object>> markAllRead(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        int count = notificationService.markAllRead(authentication.getName(), businessId);
        return ResponseEntity.ok(Map.of("markedReadCount", count));
    }
}
