package com.example.demo.user;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class CountryCodePolicy {

    public static final String UNKNOWN_COUNTRY_CODE = "ZZ";

    private static final Set<String> ISO_ALPHA_2_CODES = Set.copyOf(
            Arrays.asList(Locale.getISOCountries())
    );

    private CountryCodePolicy() {
    }

    public static String canonicalCountryCode(String countryCode) {
        return countryCode == null
                ? null
                : countryCode.strip().toUpperCase(Locale.ROOT);
    }

    public static Optional<String> normalizeIsoAlpha2(String countryCode) {
        String canonical = canonicalCountryCode(countryCode);
        return canonical != null && ISO_ALPHA_2_CODES.contains(canonical)
                ? Optional.of(canonical)
                : Optional.empty();
    }
}
