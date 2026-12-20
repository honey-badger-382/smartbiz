package com.smartbiz.controller;

import com.smartbiz.dto.AuthResponse;
import com.smartbiz.dto.ChangePasswordRequest;
import com.smartbiz.dto.DeleteAccountRequest;
import com.smartbiz.dto.LoginRequest;
import com.smartbiz.dto.RegisterRequest;
import com.smartbiz.dto.UpdateProfileRequest;
import com.smartbiz.dto.UserResponse;
import com.smartbiz.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        authService.revokeToken(authHeader);
        return ResponseEntity.ok(Map.of(
                "message", "Logged out successfully. Token has been revoked.",
                "timestamp", Instant.now().toString()
        ));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> currentUser(Authentication authentication) {
        return ResponseEntity.ok(authService.getCurrentUser(authentication.getName()));
    }

    @PutMapping("/me")
    public ResponseEntity<UserResponse> updateProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(authService.updateProfile(authentication.getName(), request));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, Object>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication
    ) {
        authService.changePassword(authentication.getName(), request);
        return ResponseEntity.ok(Map.of(
                "message", "Password changed successfully",
                "timestamp", Instant.now().toString()
        ));
    }

    @DeleteMapping("/me")
    public ResponseEntity<Map<String, Object>> deleteAccount(
            @Valid @RequestBody DeleteAccountRequest request,
            Authentication authentication
    ) {
        authService.deleteAccount(authentication.getName(), request);
        return ResponseEntity.ok(Map.of(
                "message", "Account deleted successfully",
                "timestamp", Instant.now().toString()
        ));
    }
}
