package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.*;

public record AcceptInviteRequest(@NotBlank @Size(max = 200) String token, @NotBlank @Size(max = 120) String name,
                                  @NotBlank @Size(max = 100) @Pattern(regexp = "(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}") String password) {
}