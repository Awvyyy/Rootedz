package com.example.demo.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CountryCodeResolverTest {

    @ParameterizedTest
    @CsvSource({
            "CF-IPCountry, us, US",
            "CloudFront-Viewer-Country, de, DE",
            "X-Vercel-IP-Country, ca, CA"
    })
    void resolve_supportsTrustedPlatformHeaders(
            String headerName,
            String headerValue,
            String expectedCountry
    ) {
        CountryCodeResolver resolver = new CountryCodeResolver(true, headerName);
        HttpHeaders headers = new HttpHeaders();
        headers.set(headerName, headerValue);

        assertThat(resolver.resolve(headers)).isEqualTo(expectedCountry);
    }

    @Test
    void resolve_readsOnlyTheConfiguredHeader() {
        CountryCodeResolver resolver = new CountryCodeResolver(
                true,
                "CloudFront-Viewer-Country"
        );
        HttpHeaders headers = new HttpHeaders();
        headers.set("CF-IPCountry", "ca");
        headers.set("CloudFront-Viewer-Country", "de");
        headers.set("X-Vercel-IP-Country", "us");

        assertThat(resolver.resolve(headers)).isEqualTo("DE");
    }

    @Test
    void resolve_doesNotFallThroughToAnotherProviderHeader() {
        CountryCodeResolver resolver = new CountryCodeResolver(true, "CF-IPCountry");
        HttpHeaders headers = new HttpHeaders();
        headers.set("CF-IPCountry", "XX");
        headers.set("CloudFront-Viewer-Country", "ee");

        assertThat(resolver.resolve(headers))
                .isEqualTo(CountryCodeResolver.UNKNOWN_COUNTRY_CODE);
    }

    @Test
    void resolve_whenHeadersAreMissingUsesNeutralFallback() {
        CountryCodeResolver resolver = new CountryCodeResolver(true, "CF-IPCountry");
        assertThat(resolver.resolve(new HttpHeaders()))
                .isEqualTo(CountryCodeResolver.UNKNOWN_COUNTRY_CODE);
        assertThat(resolver.resolve(null))
                .isEqualTo(CountryCodeResolver.UNKNOWN_COUNTRY_CODE);
    }

    @Test
    void resolve_whenAllValuesAreInvalidUsesNeutralFallback() {
        CountryCodeResolver resolver = new CountryCodeResolver(true, "CF-IPCountry");
        HttpHeaders headers = new HttpHeaders();
        headers.set("CF-IPCountry", "T1");
        headers.set("CloudFront-Viewer-Country", "not-a-country");
        headers.set("X-Vercel-IP-Country", "");

        assertThat(resolver.resolve(headers))
                .isEqualTo(CountryCodeResolver.UNKNOWN_COUNTRY_CODE);
    }

    @Test
    void resolve_whenHeaderTrustIsDisabledIgnoresPlatformHeaders() {
        CountryCodeResolver disabledResolver = new CountryCodeResolver(
                false,
                "CF-IPCountry"
        );
        HttpHeaders headers = new HttpHeaders();
        headers.set("CF-IPCountry", "US");

        assertThat(disabledResolver.resolve(headers))
                .isEqualTo(CountryCodeResolver.UNKNOWN_COUNTRY_CODE);
    }

    @Test
    void constructor_whenTrustedHeaderIsNotAllowedFailsFast() {
        assertThatThrownBy(() -> new CountryCodeResolver(true, "X-Country"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("app.registration.country-header")
                .hasMessageContaining("CF-IPCountry");
    }
}
