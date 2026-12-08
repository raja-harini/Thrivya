package com.example.thrivya.dto.request;

import com.example.thrivya.model.AccountRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterRequest {

    /*
     * Allows:
     * Santhosh
     * Santhosh T
     * SANTHOSH S T
     * José García
     *
     * Allows Unicode letters, with exactly one ordinary space
     * between words. Digits and punctuation are not allowed.
     */
    @NotBlank(message = "Name is required")
    @Size(
            max = 100,
            message = "Name must not exceed 100 characters"
    )
    @Pattern(
            regexp = "^[\\p{L}]+(?: [\\p{L}]+)*$",
            message = "Name may contain letters and single spaces only"
    )
    private String userName;

    @NotBlank(message = "Email is required")
    @Email(message = "Enter a valid email")
    @Size(
            max = 254,
            message = "Email must not exceed 254 characters"
    )
    private String email;

    @NotBlank(message = "Password is required")
    @Size(
            min = 8,
            max = 72,
            message = "Password must contain between 8 and 72 characters"
    )
    private String password;

    @NotNull(message = "Role is required")
    private AccountRole accountRole;

    @NotBlank(message = "Organization name is required")
    @Size(max = 180)
    private String organizationName;

    @Size(max = 120)
    private String department;

    @Size(max = 20)
    private String placementStatus;
}