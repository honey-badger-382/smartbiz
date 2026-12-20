package com.smartbiz.dto;

import com.smartbiz.entity.User;

import java.time.Instant;
import java.time.LocalDate;

public record UserResponse(
        Long id,
        String fullName,
        String email,
        String role,
        String mobileNumber,
        String gender,
        LocalDate dateOfBirth,
        String profilePhoto,
        String preferredLanguage,
        Instant createdAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getMobileNumber(),
                user.getGender(),
                user.getDateOfBirth(),
                user.getProfilePhoto(),
                user.getPreferredLanguage(),
                user.getCreatedAt()
        );
    }
}
