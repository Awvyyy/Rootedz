package com.example.demo.user;

import com.example.demo.branch.BranchRepository;
import com.example.demo.emailVerification.VerificationService;
import com.example.demo.leaf.LeafRepository;
import com.example.demo.messaging.BranchLikeRepository;
import com.example.demo.messaging.LeafLikeRepository;
import com.example.demo.root.RootRepository;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.dto.request.ChangeCountryRequest;
import com.example.demo.user.dto.request.ChangeEmailRequest;
import com.example.demo.user.dto.request.ChangeUsernameRequest;
import com.example.demo.user.dto.response.ChangeUserDataResponse;
import com.example.demo.user.dto.response.GetUserResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserIdentityCaseContractTest {

    @Mock
    UserRepository userRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    VerificationService verificationService;

    @Mock
    RootRepository rootRepository;

    @Mock
    BranchRepository branchRepository;

    @Mock
    LeafRepository leafRepository;

    @Mock
    BranchLikeRepository branchLikeRepository;

    @Mock
    LeafLikeRepository leafLikeRepository;

    @Mock
    SocialActorLock socialActorLock;

    @InjectMocks
    UserService userService;

    @Test
    void changeUsername_checksIgnoringCaseAndStoresTrimmedDisplayForm() {
        User user = user(1L, "OldName", "old@example.com");
        ChangeUsernameRequest request = new ChangeUsernameRequest("  NewName  ");

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.existsByUsernameIgnoreCase("NewName")).thenReturn(false);

        ChangeUserDataResponse response = userService.changeUsername(request, 1L);

        assertThat(user.getUsername()).isEqualTo("NewName");
        assertThat(response.username()).isEqualTo("NewName");
        verify(userRepository).existsByUsernameIgnoreCase("NewName");
    }

    @Test
    void changeEmail_checksIgnoringCaseAndStoresLowercaseCanonicalEmail() {
        User user = user(1L, "Aga", "old@example.com");
        ChangeEmailRequest request = new ChangeEmailRequest(
                "  New.Email@Example.COM  ",
                "password123"
        );

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hash")).thenReturn(true);
        when(userRepository.existsByEmailIgnoreCase("new.email@example.com"))
                .thenReturn(false);

        ChangeUserDataResponse response = userService.changeEmail(request, 1L);

        assertThat(user.getEmail()).isEqualTo("new.email@example.com");
        assertThat(response.email()).isEqualTo("new.email@example.com");
        verify(userRepository).existsByEmailIgnoreCase("new.email@example.com");
        verify(verificationService).sendVerificationEmail(user);
    }

    @Test
    void changeUsername_allowsCaseOnlyDisplayChangeWithoutSelfConflict() {
        User user = user(1L, "Aga", "aga@example.com");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        ChangeUserDataResponse response = userService.changeUsername(
                new ChangeUsernameRequest("aga"),
                1L
        );

        assertThat(response.username()).isEqualTo("aga");
        verify(userRepository, never()).existsByUsernameIgnoreCase("aga");
    }

    @Test
    void changeEmail_whenCanonicalEmailIsUnchangedDoesNotReverifyOrSelfConflict() {
        User user = user(1L, "Aga", "aga@example.com");
        user.setEmailVerified(true);
        ChangeEmailRequest request = new ChangeEmailRequest(
                "  AGA@EXAMPLE.COM  ",
                "password123"
        );

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hash")).thenReturn(true);

        ChangeUserDataResponse response = userService.changeEmail(request, 1L);

        assertThat(response.email()).isEqualTo("aga@example.com");
        assertThat(user.isEmailVerified()).isTrue();
        verify(userRepository, never()).existsByEmailIgnoreCase("aga@example.com");
        verify(verificationService, never()).sendVerificationEmail(user);
    }

    @Test
    void getUser_usesTrimmedCaseInsensitiveLookup() {
        User user = user(1L, "MixedCase", "mixed@example.com");
        when(userRepository.findByUsernameIgnoreCase("mIxEdCaSe"))
                .thenReturn(Optional.of(user));

        GetUserResponse response = userService.getUser("  mIxEdCaSe  ");

        assertThat(response.username()).isEqualTo("MixedCase");
        verify(userRepository).findByUsernameIgnoreCase("mIxEdCaSe");
    }

    @Test
    void changeUsername_rejectsUnsupportedCharactersBeforeRepositoryAccess() {
        ChangeUsernameRequest request = new ChangeUsernameRequest("bad.name");

        assertThatThrownBy(() -> userService.changeUsername(request, 1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400 BAD_REQUEST")
                .hasMessageContaining("ASCII letters");

        verifyNoInteractions(userRepository);
    }

    @Test
    void changeCountry_normalizesAndStoresAnActualIsoAlpha2Code() {
        User user = user(1L, "Aga", "aga@example.com");
        ChangeCountryRequest request = new ChangeCountryRequest("  us  ");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        ChangeUserDataResponse response = userService.changeCountry(request, 1L);

        assertThat(request.newCountryCode()).isEqualTo("US");
        assertThat(user.getCountryCode()).isEqualTo("US");
        assertThat(response.countryCode()).isEqualTo("US");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ZZ", "XX", "USA", "1A"})
    void changeCountry_rejectsValuesOutsideIsoAlpha2(String invalidCountryCode) {
        ChangeCountryRequest request = new ChangeCountryRequest(invalidCountryCode);

        assertThatThrownBy(() -> userService.changeCountry(request, 1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400 BAD_REQUEST")
                .hasMessageContaining("ISO 3166-1 alpha-2");

        verifyNoInteractions(userRepository);
    }

    private User user(Long id, String username, String email) {
        User user = new User(username, "hash", email, "EE");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
