package com.example.demo.auth;

import com.example.demo.auth.dto.request.LoginRequest;
import com.example.demo.auth.dto.request.RegisterRequest;
import com.example.demo.auth.dto.response.LoginResponse;
import com.example.demo.auth.dto.response.RegisterResponse;
import com.example.demo.emailVerification.VerificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final VerificationService verificationService;
    private final CountryCodeResolver countryCodeResolver;

    public AuthController(
            AuthService authService,
            VerificationService verificationService,
            CountryCodeResolver countryCodeResolver
    ){
        this.authService = authService;
        this.verificationService = verificationService;
        this.countryCodeResolver = countryCodeResolver;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse register(
            @Valid @RequestBody RegisterRequest request,
            @RequestHeader HttpHeaders headers
    ) {
        return authService.userRegister(request, countryCodeResolver.resolve(headers));
    }

    @PostMapping("/login")
    @ResponseStatus(HttpStatus.OK)
    public LoginResponse login (@Valid @RequestBody LoginRequest request){
        return authService.userLogin(request);
    }

    @GetMapping("/verify")
    public ResponseEntity<String> verify(
            @RequestParam String token
    ) {
        verificationService.verifyEmail(token);

        return ResponseEntity.ok("Email verified");
    }
}
