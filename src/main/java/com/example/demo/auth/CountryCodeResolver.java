package com.example.demo.auth;

import com.example.demo.user.CountryCodePolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Resolves a registration country from exactly one configured header injected by a
 * trusted edge platform. Deployments must strip client-supplied copies of that header
 * before forwarding a request. {@value #UNKNOWN_COUNTRY_CODE} is the neutral fallback
 * when no valid ISO 3166-1 alpha-2 value is available. Resolution is entirely local and
 * never performs an IP geolocation or other network request. Header trust is disabled
 * by default and must only be enabled when the origin is restricted to the configured edge.
 */
@Component
public class CountryCodeResolver {

    public static final String UNKNOWN_COUNTRY_CODE = CountryCodePolicy.UNKNOWN_COUNTRY_CODE;

    private static final List<String> ALLOWED_COUNTRY_HEADERS = List.of(
            "CF-IPCountry",
            "CloudFront-Viewer-Country",
            "X-Vercel-IP-Country"
    );

    private final boolean trustCountryHeaders;
    private final String countryHeader;

    public CountryCodeResolver(
            @Value("${app.registration.trust-country-headers:false}")
            boolean trustCountryHeaders,
            @Value("${app.registration.country-header:CF-IPCountry}")
            String countryHeader
    ) {
        this.trustCountryHeaders = trustCountryHeaders;
        this.countryHeader = allowedHeader(countryHeader);

        if (trustCountryHeaders && this.countryHeader == null) {
            throw new IllegalArgumentException(
                    "app.registration.country-header must be one of: "
                            + String.join(", ", ALLOWED_COUNTRY_HEADERS)
            );
        }
    }

    public String resolve(HttpHeaders headers) {
        if (!trustCountryHeaders || countryHeader == null || headers == null) {
            return UNKNOWN_COUNTRY_CODE;
        }

        return CountryCodePolicy.normalizeIsoAlpha2(headers.getFirst(countryHeader))
                .orElse(UNKNOWN_COUNTRY_CODE);
    }

    static String normalizeOrFallback(String countryCode) {
        return CountryCodePolicy.normalizeIsoAlpha2(countryCode)
                .orElse(UNKNOWN_COUNTRY_CODE);
    }

    private String allowedHeader(String configuredHeader) {
        if (configuredHeader == null) {
            return null;
        }

        String canonical = configuredHeader.strip();
        return ALLOWED_COUNTRY_HEADERS.stream()
                .filter(header -> header.equalsIgnoreCase(canonical))
                .findFirst()
                .orElse(null);
    }
}
