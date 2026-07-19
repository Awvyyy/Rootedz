package com.example.demo.branch;

import com.example.demo.branch.dto.request.CreateBranchRequest;
import com.example.demo.leaf.LeafRepository;
import com.example.demo.messaging.BranchLike;
import com.example.demo.messaging.BranchLikeRepository;
import com.example.demo.root.Root;
import com.example.demo.root.RootRepository;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.User;
import com.example.demo.user.UserRepository;
import com.example.demo.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BranchSocialServiceTest {

    @Mock
    UserService userService;

    @Mock
    RootRepository rootRepository;

    @Mock
    BranchRepository branchRepository;

    @Mock
    LeafRepository leafRepository;

    @Mock
    BranchLikeRepository branchLikeRepository;

    @Mock
    UserRepository userRepository;

    @Mock
    SocialActorLock socialActorLock;

    @InjectMocks
    BranchService branchService;

    @Test
    void createBranch_acquiresActorLockBeforeLoadingUserAndRoot() {
        User author = verifiedUser(1L, "author");
        Root root = new Root("Root", "Root description", 0, author);
        var request = new CreateBranchRequest(
                "Branch title",
                "Branch description",
                "Root",
                null,
                null
        );
        when(userService.validateUserById(1L)).thenReturn(author);
        when(rootRepository.findByTitle("Root")).thenReturn(Optional.of(root));
        when(branchRepository.save(any(Branch.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = branchService.createBranch(request, 1L);

        assertThat(response.title()).isEqualTo("Branch title");
        InOrder lockOrder = inOrder(
                socialActorLock,
                userService,
                rootRepository
        );
        lockOrder.verify(socialActorLock).acquire(1L);
        lockOrder.verify(userService).validateUserById(1L);
        lockOrder.verify(rootRepository).findByTitle("Root");
    }

    @Test
    void likeBranch_persistsUniqueLikeAndUpdatesRatingAndHelpfulMarks() {
        User author = verifiedUser(1L, "author");
        User liker = verifiedUser(2L, "liker");
        Branch branch = branch(10L, author, 0);
        when(userService.validateUserById(2L)).thenReturn(liker);
        when(branchRepository.findBranchByIdForUpdate(10L)).thenReturn(Optional.of(branch));
        when(branchRepository.incrementRating(10L)).thenReturn(1);
        when(userRepository.adjustCommends(1L, 1L)).thenReturn(1);

        branchService.likeBranch(10L, 2L);

        verify(branchLikeRepository).saveAndFlush(any(BranchLike.class));
        verify(branchRepository).incrementRating(10L);
        verify(userRepository).adjustCommends(1L, 1L);
        InOrder lockOrder = inOrder(socialActorLock, userService, branchRepository);
        lockOrder.verify(socialActorLock).acquire(2L);
        lockOrder.verify(userService).validateUserById(2L);
        lockOrder.verify(branchRepository).findBranchByIdForUpdate(10L);
    }

    @Test
    void likeBranch_whenUniqueConstraintRejectsDuplicateReturnsConflictWithoutCounters() {
        User author = verifiedUser(1L, "author");
        User liker = verifiedUser(2L, "liker");
        Branch branch = branch(10L, author, 1);
        when(userService.validateUserById(2L)).thenReturn(liker);
        when(branchRepository.findBranchByIdForUpdate(10L)).thenReturn(Optional.of(branch));
        doThrow(new DataIntegrityViolationException("duplicate branch like"))
                .when(branchLikeRepository).saveAndFlush(any(BranchLike.class));

        assertThatThrownBy(() -> branchService.likeBranch(10L, 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("already liked");

        verify(branchRepository, never()).incrementRating(anyLong());
        verifyNoInteractions(userRepository);
    }

    @Test
    void likeBranch_rejectsSelfLikeBeforeWritingAnything() {
        User author = verifiedUser(1L, "author");
        Branch branch = branch(10L, author, 0);
        when(userService.validateUserById(1L)).thenReturn(author);
        when(branchRepository.findBranchByIdForUpdate(10L)).thenReturn(Optional.of(branch));

        assertThatThrownBy(() -> branchService.likeBranch(10L, 1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("own branch");

        verifyNoInteractions(branchLikeRepository, userRepository);
        verify(branchRepository, never()).incrementRating(anyLong());
    }

    @Test
    void unlikeBranch_deletesExactlyOneLikeThenDecrementsBothCounters() {
        User author = verifiedUser(1L, "author");
        User liker = verifiedUser(2L, "liker");
        Branch branch = branch(10L, author, 1);
        when(userService.validateUserById(2L)).thenReturn(liker);
        when(branchRepository.findBranchByIdForUpdate(10L)).thenReturn(Optional.of(branch));
        when(branchLikeRepository.deleteLike(10L, 2L)).thenReturn(1);
        when(branchRepository.decrementRating(10L)).thenReturn(1);
        when(userRepository.adjustCommends(1L, -1L)).thenReturn(1);

        branchService.unlikeBranch(10L, 2L);

        verify(branchLikeRepository).deleteLike(10L, 2L);
        verify(branchRepository).decrementRating(10L);
        verify(userRepository).adjustCommends(1L, -1L);
        InOrder lockOrder = inOrder(socialActorLock, userService, branchRepository);
        lockOrder.verify(socialActorLock).acquire(2L);
        lockOrder.verify(userService).validateUserById(2L);
        lockOrder.verify(branchRepository).findBranchByIdForUpdate(10L);
    }

    @Test
    void unlikeBranch_whenNoLikeWasDeletedReturnsConflictWithoutCounterUpdates() {
        User author = verifiedUser(1L, "author");
        User liker = verifiedUser(2L, "liker");
        Branch branch = branch(10L, author, 0);
        when(userService.validateUserById(2L)).thenReturn(liker);
        when(branchRepository.findBranchByIdForUpdate(10L)).thenReturn(Optional.of(branch));
        when(branchLikeRepository.deleteLike(10L, 2L)).thenReturn(0);

        assertThatThrownBy(() -> branchService.unlikeBranch(10L, 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("not liked");

        verify(branchRepository, never()).decrementRating(anyLong());
        verifyNoInteractions(userRepository);
    }

    @Test
    void deleteBranch_removesReceivedLikesAndHelpfulMarksBeforeDeletingBranch() {
        User author = verifiedUser(1L, "author");
        Branch branch = branch(10L, author, 3);
        when(userService.validateUserById(1L)).thenReturn(author);
        when(branchRepository.findBranchByTitleForUpdate("Branch title"))
                .thenReturn(Optional.of(branch));
        when(leafRepository.existsByBranch_Id(10L)).thenReturn(false);
        when(branchLikeRepository.deleteAllByBranchId(10L)).thenReturn(3);
        when(userRepository.adjustCommends(1L, -3L)).thenReturn(1);

        var response = branchService.deleteBranch("Branch title", 1L);

        assertThat(response.message()).contains("deleted successfully");
        var order = inOrder(branchLikeRepository, userRepository, branchRepository);
        order.verify(branchLikeRepository).deleteAllByBranchId(10L);
        order.verify(userRepository).adjustCommends(1L, -3L);
        order.verify(branchRepository).delete(branch);
    }

    @Test
    void deleteBranch_withLeavesReturnsExplicitConflictAndPreservesLikes() {
        User author = verifiedUser(1L, "author");
        Branch branch = branch(10L, author, 2);
        when(userService.validateUserById(1L)).thenReturn(author);
        when(branchRepository.findBranchByTitleForUpdate("Branch title"))
                .thenReturn(Optional.of(branch));
        when(leafRepository.existsByBranch_Id(10L)).thenReturn(true);

        assertThatThrownBy(() -> branchService.deleteBranch("Branch title", 1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("Delete all leaves");

        verifyNoInteractions(branchLikeRepository, userRepository);
        verify(branchRepository, never()).delete(any());
    }

    private User verifiedUser(Long id, String username) {
        User user = new User(username, "hash", username + "@example.com", "EE");
        user.setEmailVerified(true);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Branch branch(Long id, User author, int rating) {
        Root root = new Root("Root", "Root description", 0, author);
        Branch branch = new Branch(
                root, author, "Branch title", "Branch description",
                0, rating, null, false, null
        );
        ReflectionTestUtils.setField(branch, "id", id);
        return branch;
    }
}
