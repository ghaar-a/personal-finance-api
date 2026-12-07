package br.com.tr.personal_finance_api.interfaces.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name must have at most 100 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 150, message = "Email must have at most 150 characters")
        String email,

        // Argon2id has no input length limit; the maximum only bounds the cost of a
        // single request.
        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 128, message = "Password must have between 8 and 128 characters")
        String password

) {}