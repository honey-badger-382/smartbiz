package com.smartbiz.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        @Size(max = 150, message = "Email must not exceed 150 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 6, max = 72, message = "Password must be between 6 and 72 characters")
        String password,

        @Size(max = 25, message = "Mobile number must not exceed 25 characters")
        String mobileNumber,

        @Size(max = 20, message = "Gender must not exceed 20 characters")
        String gender,

        LocalDate dateOfBirth,

        @Size(max = 10, message = "Preferred language must not exceed 10 characters")
        String preferredLanguage
) {
    public RegisterRequest(String fullName, String email, String password) {
        this(fullName, email, password, null, null, null, "en");
    }
}
