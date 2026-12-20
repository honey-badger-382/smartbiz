package com.smartbiz.service;

import com.smartbiz.dto.AuthResponse;
import com.smartbiz.dto.ChangePasswordRequest;
import com.smartbiz.dto.DeleteAccountRequest;
import com.smartbiz.dto.LoginRequest;
import com.smartbiz.dto.RegisterRequest;
import com.smartbiz.dto.UpdateProfileRequest;
import com.smartbiz.dto.UserResponse;
import com.smartbiz.entity.Business;
import com.smartbiz.entity.TokenBlocklist;
import com.smartbiz.entity.User;
import com.smartbiz.exception.EmailAlreadyExistsException;
import com.smartbiz.repository.BusinessRepository;
import com.smartbiz.repository.TokenBlocklistRepository;
import com.smartbiz.repository.UserRepository;
import com.smartbiz.security.JwtAuthenticationFilter;
import com.smartbiz.security.JwtService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final BusinessRepository businessRepository;
    private final TokenBlocklistRepository tokenBlocklistRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    @PersistenceContext
    private EntityManager entityManager;

    public AuthService(
            UserRepository userRepository,
            BusinessRepository businessRepository,
            TokenBlocklistRepository tokenBlocklistRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager
    ) {
        this.userRepository = userRepository;
        this.businessRepository = businessRepository;
        this.tokenBlocklistRepository = tokenBlocklistRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyExistsException(normalizedEmail);
        }

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole("OWNER");
        if (request.mobileNumber() != null && !request.mobileNumber().isBlank()) {
            user.setMobileNumber(request.mobileNumber().trim());
        }
        if (request.gender() != null && !request.gender().isBlank()) {
            user.setGender(request.gender().trim());
        }
        if (request.dateOfBirth() != null) {
            user.setDateOfBirth(request.dateOfBirth());
        }
        if (request.preferredLanguage() != null && !request.preferredLanguage().isBlank()) {
            user.setPreferredLanguage(request.preferredLanguage().trim().toLowerCase(Locale.ROOT));
        }

        User saved = userRepository.save(user);
        String token = jwtService.generateToken(saved);

        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), UserResponse.from(saved));
    }

    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), UserResponse.from(user));
    }

    public UserResponse getCurrentUser(String email) {
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateProfile(String email, UpdateProfileRequest req) {
        User user = userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        if (req.fullName() != null && !req.fullName().isBlank()) {
            user.setFullName(req.fullName().trim());
        }
        if (req.mobileNumber() != null) {
            user.setMobileNumber(req.mobileNumber().isBlank() ? null : req.mobileNumber().trim());
        }
        if (req.gender() != null) {
            user.setGender(req.gender().isBlank() ? null : req.gender().trim());
        }
        if (req.dateOfBirth() != null) {
            user.setDateOfBirth(req.dateOfBirth());
        }
        if (Boolean.TRUE.equals(req.removeProfilePhoto())) {
            user.setProfilePhoto(null);
        } else if (req.profilePhoto() != null) {
            user.setProfilePhoto(req.profilePhoto().isBlank() ? null : req.profilePhoto());
        }
        if (req.preferredLanguage() != null && !req.preferredLanguage().isBlank()) {
            user.setPreferredLanguage(req.preferredLanguage().trim().toLowerCase(Locale.ROOT));
        }
        return UserResponse.from(userRepository.saveAndFlush(user));
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest req) {
        User user = userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.saveAndFlush(user);
    }

    @Transactional
    public void deleteAccount(String email, DeleteAccountRequest req) {
        if (!req.confirmDelete()) {
            throw new IllegalArgumentException("Explicit confirmation is required to delete your account");
        }
        User user = userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Password is incorrect");
        }
        List<Business> ownedBusinesses = businessRepository.findAllByOwnerIdOrderByCreatedAtDesc(user.getId());
        if (entityManager != null && !ownedBusinesses.isEmpty()) {
            List<Long> bizIds = ownedBusinesses.stream().map(Business::getId).toList();
            entityManager.createQuery("DELETE FROM SaleItem si WHERE si.sale.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM Sale s WHERE s.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM Purchase p WHERE p.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM Expense e WHERE e.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM DailyEntry d WHERE d.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM Notification n WHERE n.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM Prediction pr WHERE pr.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM InventoryAdjustment ia WHERE ia.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM Inventory i WHERE i.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.createQuery("DELETE FROM Product prod WHERE prod.business.id IN :ids").setParameter("ids", bizIds).executeUpdate();
            entityManager.flush();
        }
        businessRepository.deleteAll(ownedBusinesses);
        userRepository.delete(user);
    }

    @Transactional
    public void revokeToken(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return;
        }
        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            return;
        }
        try {
            String hash = JwtAuthenticationFilter.sha256(token);
            if (!tokenBlocklistRepository.existsByTokenHash(hash)) {
                TokenBlocklist tb = new TokenBlocklist();
                tb.setTokenHash(hash);
                tb.setExpiresAt(jwtService.extractExpiration(token).toInstant());
                tokenBlocklistRepository.save(tb);
            }
        } catch (Exception ignored) {
            // Invalid/expired token needs no blocklist entry
        }
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
