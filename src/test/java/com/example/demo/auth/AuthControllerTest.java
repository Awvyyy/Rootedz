package com.example.demo.auth;

import com.example.demo.auth.dto.request.RegisterRequest;
import com.example.demo.auth.dto.response.RegisterResponse;
import com.example.demo.emailVerification.VerificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    AuthService authService;

    @Mock
    VerificationService verificationService;

    @Mock
    CountryCodeResolver countryCodeResolver;

    @InjectMocks
    AuthController authController;

    @Test
    void register_derivesCountryFromRequestHeaders() {
        RegisterRequest request = new RegisterRequest(
                "Aga",
                "password123",
                "aga@example.com"
        );
        HttpHeaders headers = new HttpHeaders();
        headers.set("CF-IPCountry", "CA");
        RegisterResponse expected = new RegisterResponse("Aga", "aga@example.com");

        when(countryCodeResolver.resolve(headers)).thenReturn("CA");
        when(authService.userRegister(request, "CA")).thenReturn(expected);

        RegisterResponse response = authController.register(request, headers);

        assertThat(response).isEqualTo(expected);
        verify(countryCodeResolver).resolve(headers);
        verify(authService).userRegister(request, "CA");
    }
}
