package com.example.demo.leaf;

import com.example.demo.branch.Branch;
import com.example.demo.branch.BranchRepository;
import com.example.demo.leaf.dto.request.EditLeafRequest;
import com.example.demo.leaf.dto.response.GetAllLeaves;
import com.example.demo.leaf.dto.response.LeafResponse;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeafReadAndMoveContractTest {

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
    void getLeaves_batchesLikedStateForCurrentViewer() {
        User firstAuthor = user(1L, "aga", true);
        User secondAuthor = user(2L, "bob", true);
        Branch branch = branch(10L, firstAuthor, "Streams", 2);
        Instant firstCreatedAt = Instant.parse("2026-07-15T10:00:00Z");
        Instant firstUpdatedAt = Instant.parse("2026-07-15T10:10:00Z");
        Instant secondCreatedAt = Instant.parse("2026-07-15T11:00:00Z");
        Instant secondUpdatedAt = Instant.parse("2026-07-15T11:10:00Z");
        Leaf first = leaf(101L, branch, firstAuthor, "First comment", 5,
                firstCreatedAt, firstUpdatedAt);
        Leaf second = leaf(102L, branch, secondAuthor, "Second comment", 2,
                secondCreatedAt, secondUpdatedAt);

        when(branchRepository.existsById(10L)).thenReturn(true);
        when(leafRepository.findAllByBranch_IdOrderByCreatedAtAscIdAsc(
                eq(10L),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(
                List.of(first, second),
                PageRequest.of(0, 2),
                4
        ));
        when(leafLikeRepository.findLikedLeafIds(9L, List.of(101L, 102L)))
                .thenReturn(Set.of(101L));

        GetAllLeaves response = leafService.getLeaves(10L, 9L, 0, 2);

        assertThat(response.leaves()).containsExactly(
                new LeafResponse(
                        101L, 10L, "aga", "Streams", "First comment", 5,
                        true, firstCreatedAt, firstUpdatedAt
                ),
                new LeafResponse(
                        102L, 10L, "bob", "Streams", "Second comment", 2,
                        false, secondCreatedAt, secondUpdatedAt
                )
        );
        assertThat(response.page()).isZero();
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(4);
        assertThat(response.totalPages()).isEqualTo(2);
        assertThat(response.hasNext()).isTrue();
        verify(leafLikeRepository).findLikedLeafIds(9L, List.of(101L, 102L));
        verify(leafLikeRepository, never())
                .existsByLeaf_IdAndUser_Id(anyLong(), anyLong());
    }

    @Test
    void getLeaves_forAnonymousViewerSkipsLikeLookup() {
        User author = user(1L, "aga", true);
        Branch branch = branch(10L, author, "Streams", 1);
        Leaf leaf = leaf(
                101L, branch, author, "Comment", 0,
                Instant.parse("2026-07-15T10:00:00Z"),
                Instant.parse("2026-07-15T10:00:00Z")
        );
        when(branchRepository.existsById(10L)).thenReturn(true);
        when(leafRepository.findAllByBranch_IdOrderByCreatedAtAscIdAsc(
                eq(10L),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(
                List.of(leaf),
                PageRequest.of(0, 25),
                1
        ));

        GetAllLeaves response = leafService.getLeaves(10L, null, 0, 25);

        assertThat(response.leaves()).singleElement()
                .extracting(LeafResponse::likedByCurrentUser)
                .isEqualTo(false);
        verifyNoInteractions(leafLikeRepository);
    }

    @Test
    void getLeaves_whenBranchMissingDoesNotLoadLeavesOrLikes() {
        when(branchRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> leafService.getLeaves(99L, 9L, 0, 25))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");

        verify(leafRepository, never())
                .findAllByBranch_IdOrderByCreatedAtAscIdAsc(eq(99L), any());
        verifyNoInteractions(leafLikeRepository);
    }

    @Test
    void editLeaf_moveLocksAndUpdatesBranchesInAscendingOrderWithoutChangingProfileCount() {
        User owner = user(1L, "aga", true);
        Branch previousBranch = branch(10L, owner, "Streams", 2);
        Branch destinationBranch = branch(20L, owner, "Collections", 4);
        Leaf leaf = leaf(
                101L, previousBranch, owner, "Same commentary", 3,
                Instant.parse("2026-07-15T10:00:00Z"),
                Instant.parse("2026-07-15T10:10:00Z")
        );
        EditLeafRequest request = new EditLeafRequest(20L, "Same commentary");
        when(userService.validateUserById(1L)).thenReturn(owner);
        when(leafRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(leaf));
        when(branchRepository.findBranchByIdForUpdate(10L))
                .thenReturn(Optional.of(previousBranch));
        when(branchRepository.findBranchByIdForUpdate(20L))
                .thenReturn(Optional.of(destinationBranch));
        when(leafRepository.existsByCommentaryAndUserAndBranch(
                "Same commentary", owner, destinationBranch
        )).thenReturn(false);
        when(branchRepository.adjustCommentsCount(10L, -1)).thenReturn(1);
        when(branchRepository.adjustCommentsCount(20L, 1)).thenReturn(1);

        LeafResponse response = leafService.editLeaf(101L, request, 1L);

        assertThat(leaf.getBranch()).isSameAs(destinationBranch);
        assertThat(response.branchId()).isEqualTo(20L);
        assertThat(response.branchName()).isEqualTo("Collections");
        InOrder order = inOrder(branchRepository);
        order.verify(branchRepository).findBranchByIdForUpdate(10L);
        order.verify(branchRepository).findBranchByIdForUpdate(20L);
        order.verify(branchRepository).adjustCommentsCount(10L, -1);
        order.verify(branchRepository).adjustCommentsCount(20L, 1);
        verifyNoInteractions(userRepository);
    }

    private User user(Long id, String username, boolean verified) {
        User user = new User(username, "hash", username + "@example.com", "EE");
        user.setEmailVerified(verified);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Branch branch(Long id, User author, String title, int commentsCount) {
        Root root = new Root("Root", "Root description", 0, author);
        Branch branch = new Branch(
                root, author, title, title + " description", commentsCount,
                0, null, false, null
        );
        ReflectionTestUtils.setField(branch, "id", id);
        return branch;
    }

    private Leaf leaf(
            Long id,
            Branch branch,
            User author,
            String commentary,
            int rating,
            Instant createdAt,
            Instant updatedAt
    ) {
        Leaf leaf = new Leaf(branch, author, commentary, rating);
        ReflectionTestUtils.setField(leaf, "id", id);
        ReflectionTestUtils.setField(leaf, "createdAt", createdAt);
        ReflectionTestUtils.setField(leaf, "updatedAt", updatedAt);
        return leaf;
    }
}
