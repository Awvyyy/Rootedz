package com.example.demo.auth;

import com.example.demo.auth.dto.request.LoginRequest;
import com.example.demo.auth.dto.request.RegisterRequest;
import com.example.demo.auth.dto.response.LoginResponse;
import com.example.demo.auth.dto.response.RegisterResponse;
import com.example.demo.emailVerification.VerificationService;
import com.example.demo.token.JwtService;
import com.example.demo.user.User;
import com.example.demo.user.UserIdentityNormalizer;
import com.example.demo.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

@Service
public class AuthService {

    static final String DUMMY_PASSWORD_HASH =
            "$2a$10$5Aygtqx489NEjmH0xcS5NegglkkJ0tD6Twqv1zp67IlDls.m9Moe.";
    static final String INVALID_CREDENTIALS_MESSAGE = "Wrong username or password";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final VerificationService verificationService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            VerificationService verificationService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.verificationService = verificationService;
    }

    @Transactional
    public RegisterResponse userRegister(RegisterRequest request, String countryCode) {
        String username = UserIdentityNormalizer.canonicalUsername(request.username());
        String email = UserIdentityNormalizer.canonicalEmail(request.email());
        validateCanonicalUsername(username);

        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Username is taken"
            );
        }

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email is already registered"
            );
        }

        User user = new User(
                username,
                passwordEncoder.encode(request.password()),
                email,
                CountryCodeResolver.normalizeOrFallback(countryCode)
        );

        userRepository.save(user);
        verificationService.sendVerificationEmail(user);

        return new RegisterResponse(user.getUsername(), user.getEmail());

    }

    @Transactional(readOnly = true)
    public LoginResponse userLogin(LoginRequest request) {
        String username = UserIdentityNormalizer.canonicalUsername(request.username());
        Optional<User> foundUser = userRepository.findByUsernameIgnoreCase(username);
        String passwordHash = foundUser
                .map(User::getPasswordHash)
                .orElse(DUMMY_PASSWORD_HASH);
        boolean passwordMatches = passwordEncoder.matches(request.password(), passwordHash);

        if (foundUser.isEmpty() || !passwordMatches) {
            throw invalidCredentials();
        }

        User user = foundUser.get();
        String accessToken = jwtService.generateToken(user);
        return new LoginResponse(accessToken, "Bearer");

    }

    private void validateCanonicalUsername(String username) {
        if (!UserIdentityNormalizer.hasValidUsernameLength(username)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Username must be between 3 and 33 characters after trimming"
            );
        }

        if (!UserIdentityNormalizer.isValidUsernameForWrite(username)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    UserIdentityNormalizer.USERNAME_WRITE_MESSAGE
            );
        }
    }

    private ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                INVALID_CREDENTIALS_MESSAGE
        );
    }
}
