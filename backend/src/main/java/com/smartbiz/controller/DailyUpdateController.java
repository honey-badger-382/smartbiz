package com.smartbiz.controller;

import com.smartbiz.service.DailyUpdateService;
import com.smartbiz.service.DailyUpdateService.DailyUpdateRequest;
import com.smartbiz.service.DailyUpdateService.DailyUpdateResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/businesses/{businessId}/daily-updates")
public class DailyUpdateController {

    private final DailyUpdateService dailyUpdateService;

    public DailyUpdateController(DailyUpdateService dailyUpdateService) {
        this.dailyUpdateService = dailyUpdateService;
    }

    @GetMapping
    public ResponseEntity<List<DailyUpdateResponse>> list(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(dailyUpdateService.listDailyUpdates(authentication.getName(), businessId));
    }

    @PostMapping
    public ResponseEntity<DailyUpdateResponse> create(
            @PathVariable Long businessId,
            @RequestBody DailyUpdateRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dailyUpdateService.recordDailyUpdate(authentication.getName(), businessId, request));
    }
}
