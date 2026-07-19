package com.example.demo.user;

import com.example.demo.branch.BranchRepository;
import com.example.demo.emailVerification.VerificationService;
import com.example.demo.leaf.LeafRepository;
import com.example.demo.messaging.BranchLikeRepository;
import com.example.demo.messaging.LeafLikeRepository;
import com.example.demo.root.RootRepository;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.dto.response.CurrentUserResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserCurrentUserContractTest {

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
    void getCurrentUser_returnsCompletePrivateProfile() {
        Instant createdAt = Instant.parse("2025-12-01T08:30:00Z");
        User user = new User("aga", "hash", "aga@example.com", "EE");
        user.setEmailVerified(true);
        user.setContainsProfilePicture(true);
        user.setProfilePictureUrl("https://cdn.example/aga.jpg");
        user.setCommends(17L);
        user.setMessages(23L);
        ReflectionTestUtils.setField(user, "id", 7L);
        ReflectionTestUtils.setField(user, "createdAt", createdAt);

        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        CurrentUserResponse response = userService.getCurrentUser(7L);

        assertThat(response).isEqualTo(new CurrentUserResponse(
                7L,
                "aga",
                "aga@example.com",
                true,
                true,
                "https://cdn.example/aga.jpg",
                "EE",
                17L,
                23L,
                createdAt
        ));
    }

    @Test
    void getCurrentUser_whenUserIsMissingThrowsNotFound() {
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getCurrentUser(404L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");
    }
}
