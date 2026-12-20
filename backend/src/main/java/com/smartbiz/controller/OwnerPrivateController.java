package com.smartbiz.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/owner")
public class OwnerPrivateController {

    @GetMapping("/verify")
    public ResponseEntity<Map<String, Object>> verifyProtectedAccess(Authentication authentication) {
        return ResponseEntity.ok(Map.of(
                "message", "Access granted to protected owner endpoint",
                "email", authentication.getName(),
                "authorities", authentication.getAuthorities().stream().map(Object::toString).toList(),
                "timestamp", Instant.now().toString()
        ));
    }
}
