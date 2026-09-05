package com.nilechainlabs.authentication.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Plain Home Cell self-registration — no branch selection, no external customer record.
 *  A successful signup creates a user with the {@code MEMBER} role. */
public record PublicSignupRequest(
        @NotBlank(message = "firstName is required") String firstName,
        @NotBlank(message = "lastName is required") String lastName,
        @NotBlank(message = "email is required") @Email(message = "email must be valid") String email,
        @NotBlank(message = "mobileNumber is required") String mobileNumber,
        @NotBlank(message = "password is required") @Size(min = 8, message = "password must be at least 8 characters") String password,
        @NotBlank(message = "confirmPassword is required") String confirmPassword) {
}
