package com.smartbiz.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateProfileRequest(
        @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters")
        String fullName,

        @Size(max = 25, message = "Mobile number must not exceed 25 characters")
        String mobileNumber,

        @Size(max = 20, message = "Gender must not exceed 20 characters")
        String gender,

        LocalDate dateOfBirth,

        String profilePhoto,

        Boolean removeProfilePhoto,

        @Size(max = 10)
        String preferredLanguage
) {
}
