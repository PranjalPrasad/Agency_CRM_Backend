package com.DM.CRM.dto.requestDto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record SignupRequest(@Valid @NotNull Workspace agency, @Valid @NotNull Admin admin,
                            @AssertTrue boolean acceptTerms) {

    public record Workspace(@NotBlank @Size(max = 150) String name,
                            @NotBlank @Pattern(regexp = "[a-z0-9][a-z0-9-]{1,61}[a-z0-9]") String subdomain,
                            @NotBlank String country, @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
                            @NotBlank @Size(max = 60) String timeZone) {
    }

    public record Admin(@NotBlank @Size(max = 120) String name, @NotBlank @Email @Size(max = 190) String email,
                        @Pattern(regexp = "\\+[1-9]\\d{7,14}") String phone,
                        @NotBlank @Size(max = 100) @Pattern(regexp = "(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}") String password) {
    }
}