package com.DM.CRM.dto.requestDto;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Create or update a contact person of a client.
 */
public record ClientContactRequest(
        @NotBlank @Size(max = 120) String name,
        @JsonAlias("role") @Size(max = 80) String designation,
        @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Phone must have 7 to 20 digits") String phone,
        @Email @Size(max = 190) String email,
        Boolean primaryContact) {
}