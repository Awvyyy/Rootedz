package com.example.demo.leaf;

import com.example.demo.branch.Branch;
import com.example.demo.branch.BranchRepository;
import com.example.demo.leaf.dto.request.CreateLeafRequest;
import com.example.demo.leaf.dto.response.DeleteLeafResponse;
import com.example.demo.leaf.dto.response.LeafResponse;
import com.example.demo.messaging.LeafLike;
import com.example.demo.messaging.LeafLikeRepository;
import com.example.demo.outbox.OutboxEventService;
import com.example.demo.social.SocialActorLock;
import com.example.demo.root.Root;
import com.example.demo.user.User;
import com.example.demo.user.UserRepository;
import com.example.demo.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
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
class LeafServiceTest {

    @Mock
    LeafRepository leafRepository;

    @Mock
    BranchRepository branchRepository;

    @Mock
    UserService userService;

    @Mock
    UserRepository userRepository;

    @Mock
    LeafLikeRepository leafLikeRepository;

    @Mock
    OutboxEventService outboxEventService;

    @Mock
    SocialActorLock socialActorLock;

    @InjectMocks
    LeafService leafService;

    @Test
    void createLeaf_incrementsBranchAndProfileCommentCountersAtomically() {
        User author = verifiedUser(1L, "author");
        Branch branch = branch(10L, author, 0);
        CreateLeafRequest request = new CreateLeafRequest(10L, "Nice post");
        when(userService.validateUserById(1L)).thenReturn(author);
        when(branchRepository.findBranchByIdForUpdate(10L)).thenReturn(Optional.of(branch));
        when(leafRepository.existsByCommentaryAndUserAndBranch(
                "Nice post", author, branch
        )).thenReturn(false);
        when(branchRepository.adjustCommentsCount(10L, 1)).thenReturn(1);
        when(userRepository.adjustMessages(1L, 1L)).thenReturn(1);

        LeafResponse response = leafService.createLeaf(request, 1L);

        assertThat(response.authorName()).isEqualTo("author");
        assertThat(response.commentary()).isEqualTo("Nice post");
        assertThat(response.rating()).isZero();
        verify(leafRepository).saveAndFlush(any(Leaf.class));
        verify(branchRepository).adjustCommentsCount(10L, 1);
        verify(userRepository).adjustMessages(1L, 1L);
        InOrder lockOrder = inOrder(
                socialActorLock,
                userService,
                branchRepository
        );
        lockOrder.verify(socialActorLock).acquire(1L);
        lockOrder.verify(userService).validateUserById(1L);
        lockOrder.verify(branchRepository).findBranchByIdForUpdate(10L);
    }

    @Test
    void createLeaf_whenBranchCounterUpdateAffectsNoRowFailsBeforeProfileIncrement() {
        User author = verifiedUser(1L, "author");
        Branch branch = branch(10L, author, 0);
        CreateLeafRequest request = new CreateLeafRequest(10L, "Nice post");
        when(userService.validateUserById(1L)).thenReturn(author);
        when(branchRepository.findBranchByIdForUpdate(10L)).thenReturn(Optional.of(branch));
        when(branchRepository.adjustCommentsCount(10L, 1)).thenReturn(0);

        assertThatThrownBy(() -> leafService.createLeaf(request, 1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Branch comments count");

        verify(userRepository, never()).adjustMessages(anyLong(), anyLong());
    }

    @Test
    void createLeaf_whenUserIsUnverifiedFailsBeforeLoadingBranch() {
        User author = user(1L, "author", false);
        when(userService.validateUserById(1L)).thenReturn(author);

        assertThatThrownBy(() -> leafService.createLeaf(
                new CreateLeafRequest(10L, "Nice post"), 1L
        ))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403 FORBIDDEN");

        verify(branchRepository, never()).findBranchByIdForUpdate(anyLong());
        verify(leafRepository, never()).saveAndFlush(any());
    }

    @Test
    void likeLeaf_updatesRatingHelpfulMarksAndOutboxAfterPersistingLike() {
        User author = verifiedUser(1L, "author");
        User liker = verifiedUser(2L, "liker");
        Branch branch = branch(10L, author, 0);
        Leaf leaf = leaf(100L, branch, author, "Nice post", 0);
        when(userService.validateUserById(2L)).thenReturn(liker);
        when(leafRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(leaf));
        when(leafRepository.incrementRating(100L)).thenReturn(1);
        when(userRepository.adjustCommends(1L, 1L)).thenReturn(1);

        leafService.likeLeaf(100L, 2L);

        verify(leafLikeRepository).saveAndFlush(any(LeafLike.class));
        verify(leafRepository).incrementRating(100L);
        verify(userRepository).adjustCommends(1L, 1L);
        verify(outboxEventService).saveLeafLikedEvent(100L, 10L, 2L);
        InOrder lockOrder = inOrder(socialActorLock, userService, leafRepository);
        lockOrder.verify(socialActorLock).acquire(2L);
        lockOrder.verify(userService).validateUserById(2L);
        lockOrder.verify(leafRepository).findByIdForUpdate(100L);
    }

    @Test
    void likeLeaf_duplicateConstraintReturnsConflictWithoutCountersOrOutbox() {
        User author = verifiedUser(1L, "author");
        User liker = verifiedUser(2L, "liker");
        Leaf leaf = leaf(100L, branch(10L, author, 1), author, "Nice post", 1);
        when(userService.validateUserById(2L)).thenReturn(liker);
        when(leafRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(leaf));
        doThrow(new DataIntegrityViolationException("duplicate leaf like"))
                .when(leafLikeRepository).saveAndFlush(any(LeafLike.class));

        assertThatThrownBy(() -> leafService.likeLeaf(100L, 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("already liked");

        verify(leafRepository, never()).incrementRating(anyLong());
        verifyNoInteractions(userRepository, outboxEventService);
    }

    @Test
    void likeLeaf_rejectsSelfLikeBeforeWritingAnything() {
        User author = verifiedUser(1L, "author");
        Leaf leaf = leaf(100L, branch(10L, author, 0), author, "Nice post", 0);
        when(userService.validateUserById(1L)).thenReturn(author);
        when(leafRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(leaf));

        assertThatThrownBy(() -> leafService.likeLeaf(100L, 1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("own leaf");

        verifyNoInteractions(leafLikeRepository, userRepository, outboxEventService);
        verify(leafRepository, never()).incrementRating(anyLong());
    }

    @Test
    void unlikeLeaf_deletesExactlyOneLikeThenDecrementsRatingAndHelpfulMarks() {
        User author = verifiedUser(1L, "author");
        User liker = verifiedUser(2L, "liker");
        Leaf leaf = leaf(100L, branch(10L, author, 1), author, "Nice post", 1);
        when(userService.validateUserById(2L)).thenReturn(liker);
        when(leafRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(leaf));
        when(leafLikeRepository.deleteLike(100L, 2L)).thenReturn(1);
        when(leafRepository.decrementRating(100L)).thenReturn(1);
        when(userRepository.adjustCommends(1L, -1L)).thenReturn(1);

        leafService.unlikeLeaf(100L, 2L);

        verify(leafLikeRepository).deleteLike(100L, 2L);
        verify(leafRepository).decrementRating(100L);
        verify(userRepository).adjustCommends(1L, -1L);
        verify(outboxEventService).saveLeafUnlikedEvent(100L, 10L, 2L);
        InOrder lockOrder = inOrder(socialActorLock, userService, leafRepository);
        lockOrder.verify(socialActorLock).acquire(2L);
        lockOrder.verify(userService).validateUserById(2L);
        lockOrder.verify(leafRepository).findByIdForUpdate(100L);
    }

    @Test
    void unlikeLeaf_whenNoLikeWasDeletedReturnsConflictWithoutSideEffects() {
        User author = verifiedUser(1L, "author");
        User liker = verifiedUser(2L, "liker");
        Leaf leaf = leaf(100L, branch(10L, author, 0), author, "Nice post", 0);
        when(userService.validateUserById(2L)).thenReturn(liker);
        when(leafRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(leaf));
        when(leafLikeRepository.deleteLike(100L, 2L)).thenReturn(0);

        assertThatThrownBy(() -> leafService.unlikeLeaf(100L, 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("not liked");

        verify(leafRepository, never()).decrementRating(anyLong());
        verifyNoInteractions(userRepository, outboxEventService);
    }

    @Test
    void deleteLeaf_subtractsReceivedLikesAndBothCommentCountersBeforeRemoval() {
        User author = verifiedUser(1L, "author");
        Branch branch = branch(10L, author, 1);
        Leaf leaf = leaf(100L, branch, author, "Nice post", 3);
        when(userService.validateUserById(1L)).thenReturn(author);
        when(leafRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(leaf));
        when(leafLikeRepository.deleteAllByLeafId(100L)).thenReturn(3);
        when(userRepository.adjustCommends(1L, -3L)).thenReturn(1);
        when(branchRepository.adjustCommentsCount(10L, -1)).thenReturn(1);
        when(userRepository.adjustMessages(1L, -1L)).thenReturn(1);

        DeleteLeafResponse response = leafService.deleteLeaf(100L, 1L);

        assertThat(response.message()).isEqualTo("Leaf: Nice post deleted successfully");
        InOrder order = inOrder(
                leafLikeRepository, userRepository, leafRepository, branchRepository
        );
        order.verify(leafLikeRepository).deleteAllByLeafId(100L);
        order.verify(userRepository).adjustCommends(1L, -3L);
        order.verify(leafRepository).delete(leaf);
        order.verify(branchRepository).adjustCommentsCount(10L, -1);
        order.verify(userRepository).adjustMessages(1L, -1L);
    }

    @Test
    void deleteLeaf_whenRequesterIsNotOwnerPreservesLikesAndCounters() {
        User owner = verifiedUser(1L, "owner");
        User requester = verifiedUser(2L, "requester");
        Leaf leaf = leaf(100L, branch(10L, owner, 1), owner, "Nice post", 0);
        when(userService.validateUserById(2L)).thenReturn(requester);
        when(leafRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(leaf));

        assertThatThrownBy(() -> leafService.deleteLeaf(100L, 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403 FORBIDDEN");

        verify(leafLikeRepository, never()).deleteAllByLeafId(anyLong());
        verify(leafRepository, never()).delete(any());
        verifyNoInteractions(userRepository);
    }

    private User verifiedUser(Long id, String username) {
        return user(id, username, true);
    }

    private User user(Long id, String username, boolean verified) {
        User user = new User(username, "hash", username + "@example.com", "EE");
        user.setEmailVerified(verified);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Branch branch(Long id, User author, int commentsCount) {
        Root root = new Root("Root", "Root description", 0, author);
        Branch branch = new Branch(
                root, author, "Branch title", "Branch description",
                commentsCount, 0, null, false, null
        );
        ReflectionTestUtils.setField(branch, "id", id);
        return branch;
    }

    private Leaf leaf(
            Long id,
            Branch branch,
            User author,
            String commentary,
            int rating
    ) {
        Leaf leaf = new Leaf(branch, author, commentary, rating);
        ReflectionTestUtils.setField(leaf, "id", id);
        return leaf;
    }
}
