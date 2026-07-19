package com.example.demo.root;

import com.example.demo.branch.BranchRepository;
import com.example.demo.root.dto.request.CreateRootRequest;
import com.example.demo.root.dto.request.UpdateRootDescriptionRequest;
import com.example.demo.root.dto.response.RootResponse;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.User;
import com.example.demo.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RootServiceTest {

    @Mock
    UserService userService;

    @Mock
    RootRepository rootRepository;

    @Mock
    BranchRepository branchRepository;

    @Mock
    SocialActorLock socialActorLock;

    @InjectMocks
    RootService rootService;

    @Test
    void createRoot_whenUserIsVerifiedAndTitleIsFree_createsRoot() {
        User user = verifiedUser(1L);
        CreateRootRequest request = new CreateRootRequest("Java", "Java discussion");

        when(userService.validateUserById(1L)).thenReturn(user);
        when(rootRepository.existsByTitle("Java")).thenReturn(false);

        RootResponse response = rootService.createRoot(request, 1L);

        assertThat(response.title()).isEqualTo("Java");
        assertThat(response.description()).isEqualTo("Java discussion");
        assertThat(response.authorUsername()).isEqualTo("aga");
        verify(rootRepository).save(any(Root.class));
        var order = inOrder(socialActorLock, userService);
        order.verify(socialActorLock).acquire(1L);
        order.verify(userService).validateUserById(1L);
    }

    @Test
    void createRoot_whenEmailIsNotVerified_throwsForbidden() {
        User user = new User("aga", "hash", "aga@example.com", "EE");
        CreateRootRequest request = new CreateRootRequest("Java", "Java discussion");

        when(userService.validateUserById(1L)).thenReturn(user);

        assertThatThrownBy(() -> rootService.createRoot(request, 1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403 FORBIDDEN");

        verify(rootRepository, never()).save(any());
    }

    @Test
    void createRoot_whenTitleIsTaken_throwsConflict() {
        User user = verifiedUser(1L);
        CreateRootRequest request = new CreateRootRequest("Java", "Java discussion");

        when(userService.validateUserById(1L)).thenReturn(user);
        when(rootRepository.existsByTitle("Java")).thenReturn(true);

        assertThatThrownBy(() -> rootService.createRoot(request, 1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT");

        verify(rootRepository, never()).save(any());
    }

    @Test
    void updateRootDescription_whenUserIsOwner_updatesDescription() {
        User user = verifiedUser(1L);
        Root root = new Root("Java", "Old description", 0, user);
        UpdateRootDescriptionRequest request = new UpdateRootDescriptionRequest("New description");

        when(userService.validateUserById(1L)).thenReturn(user);
        when(rootRepository.findByTitle("Java")).thenReturn(Optional.of(root));

        RootResponse response = rootService.updateRootDescription("Java", request, 1L);

        assertThat(root.getDescription()).isEqualTo("New description");
        assertThat(response.description()).isEqualTo("New description");
    }

    @Test
    void updateRootDescription_whenUserIsNotOwner_throwsForbidden() {
        User owner = verifiedUser(1L);
        User anotherUser = verifiedUser(2L);
        Root root = new Root("Java", "Old description", 0, owner);
        UpdateRootDescriptionRequest request = new UpdateRootDescriptionRequest("New description");

        when(userService.validateUserById(2L)).thenReturn(anotherUser);
        when(rootRepository.findByTitle("Java")).thenReturn(Optional.of(root));

        assertThatThrownBy(() -> rootService.updateRootDescription("Java", request, 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403 FORBIDDEN");
    }

    @Test
    void deleteRoot_whenEmptyAndOwned_deletesRoot() {
        User owner = verifiedUser(1L);
        Root root = root(10L, owner);
        when(userService.validateUserById(1L)).thenReturn(owner);
        when(rootRepository.findByTitleForUpdate("Java")).thenReturn(Optional.of(root));
        when(branchRepository.existsByRoot_Id(10L)).thenReturn(false);

        var response = rootService.deleteRoot("Java", 1L);

        assertThat(response.message()).isEqualTo("Root: Java deleted successfully");
        verify(rootRepository).delete(root);
    }

    @Test
    void deleteRoot_whenBranchesExist_returnsConflictAndPreservesRoot() {
        User owner = verifiedUser(1L);
        Root root = root(10L, owner);
        when(userService.validateUserById(1L)).thenReturn(owner);
        when(rootRepository.findByTitleForUpdate("Java")).thenReturn(Optional.of(root));
        when(branchRepository.existsByRoot_Id(10L)).thenReturn(true);

        assertThatThrownBy(() -> rootService.deleteRoot("Java", 1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("Delete all branches");

        verify(rootRepository, never()).delete(any());
    }

    @Test
    void deleteRoot_whenRequesterIsNotOwner_returnsForbidden() {
        User owner = verifiedUser(1L);
        User requester = verifiedUser(2L);
        Root root = root(10L, owner);
        when(userService.validateUserById(2L)).thenReturn(requester);
        when(rootRepository.findByTitleForUpdate("Java")).thenReturn(Optional.of(root));

        assertThatThrownBy(() -> rootService.deleteRoot("Java", 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403 FORBIDDEN");

        verifyNoInteractions(branchRepository);
        verify(rootRepository, never()).delete(any());
    }

    private Root root(Long id, User owner) {
        Root root = new Root("Java", "Java discussion", 0, owner);
        ReflectionTestUtils.setField(root, "id", id);
        return root;
    }

    private User verifiedUser(Long id) {
        User user = new User("aga", "hash", "aga@example.com", "EE");
        user.setEmailVerified(true);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
