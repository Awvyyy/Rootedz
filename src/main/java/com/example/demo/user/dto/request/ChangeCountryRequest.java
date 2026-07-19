package com.example.demo.user.dto.request;

import com.example.demo.user.CountryCodePolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ChangeCountryRequest(
        @NotBlank(message = "Country code is required")
        @Pattern(regexp = "^[A-Z]{2}$", message = "Country code must contain 2 uppercase letters")
        String newCountryCode
) {
    public ChangeCountryRequest {
        newCountryCode = CountryCodePolicy.canonicalCountryCode(newCountryCode);
    }
}
