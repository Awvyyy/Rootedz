package com.example.demo.branch;

import com.example.demo.branch.dto.response.BranchResponse;
import com.example.demo.branch.dto.response.GetAllBranches;
import com.example.demo.leaf.LeafRepository;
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
class BranchReadContractTest {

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
    void getBranches_batchesLikedStateForCurrentViewer() {
        User author = user(1L, "aga");
        Root root = root(5L, "Java", author);
        Instant newestCreatedAt = Instant.parse("2026-07-15T12:00:00Z");
        Instant newestUpdatedAt = Instant.parse("2026-07-15T12:30:00Z");
        Instant olderCreatedAt = Instant.parse("2026-07-14T12:00:00Z");
        Instant olderUpdatedAt = Instant.parse("2026-07-14T12:30:00Z");
        Branch newest = branch(
                31L, root, author, "Streams", "Streams discussion", 4, 8,
                "java,streams", true, "https://cdn.example/streams.jpg",
                newestCreatedAt, newestUpdatedAt
        );
        Branch older = branch(
                30L, root, author, "Collections", "Collections discussion", 2, 3,
                "java,collections", false, null, olderCreatedAt, olderUpdatedAt
        );

        when(branchRepository.findAllByRoot_TitleOrderByCreatedAtDescIdDesc(
                eq("Java"),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(
                List.of(newest, older),
                PageRequest.of(0, 2),
                3
        ));
        when(branchLikeRepository.findLikedBranchIds(9L, List.of(31L, 30L)))
                .thenReturn(Set.of(31L));

        GetAllBranches response = branchService.getBranches("Java", 9L, 0, 2);

        assertThat(response.branches()).containsExactly(
                new BranchResponse(
                        31L, 5L, "Java", "Streams", "Streams discussion", 4, 8,
                        "java,streams", true, "https://cdn.example/streams.jpg", "aga",
                        true, newestCreatedAt, newestUpdatedAt
                ),
                new BranchResponse(
                        30L, 5L, "Java", "Collections", "Collections discussion", 2, 3,
                        "java,collections", false, null, "aga",
                        false, olderCreatedAt, olderUpdatedAt
                )
        );
        assertThat(response.page()).isZero();
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(3);
        assertThat(response.totalPages()).isEqualTo(2);
        assertThat(response.hasNext()).isTrue();
        verify(branchLikeRepository).findLikedBranchIds(9L, List.of(31L, 30L));
        verify(branchLikeRepository, never())
                .existsByBranch_IdAndUser_Id(anyLong(), anyLong());
    }

    @Test
    void getBranches_forAnonymousViewerSkipsLikeLookup() {
        User author = user(1L, "aga");
        Root root = root(5L, "Java", author);
        Branch branch = branch(
                31L, root, author, "Streams", "Streams discussion", 0, 0,
                null, false, null,
                Instant.parse("2026-07-15T12:00:00Z"),
                Instant.parse("2026-07-15T12:00:00Z")
        );
        when(branchRepository.findAllByOrderByCreatedAtDescIdDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(
                        List.of(branch),
                        PageRequest.of(0, 25),
                        1
                ));

        GetAllBranches response = branchService.getBranches("   ", null, 0, 25);

        assertThat(response.branches()).singleElement()
                .extracting(BranchResponse::likedByCurrentUser)
                .isEqualTo(false);
        verifyNoInteractions(branchLikeRepository);
    }

    @Test
    void getBranch_mapsViewerLikeState() {
        User author = user(1L, "aga");
        Root root = root(5L, "Java", author);
        Instant createdAt = Instant.parse("2026-07-15T12:00:00Z");
        Instant updatedAt = Instant.parse("2026-07-15T13:00:00Z");
        Branch branch = branch(
                31L, root, author, "Streams", "Streams discussion", 4, 8,
                "java,streams", true, "https://cdn.example/streams.jpg",
                createdAt, updatedAt
        );
        when(branchRepository.findBranchById(31L)).thenReturn(Optional.of(branch));
        when(branchLikeRepository.existsByBranch_IdAndUser_Id(31L, 9L)).thenReturn(true);

        BranchResponse response = branchService.getBranch(31L, 9L);

        assertThat(response.likedByCurrentUser()).isTrue();
        assertThat(response.authorName()).isEqualTo("aga");
    }

    @Test
    void getBranch_whenMissingThrowsNotFound() {
        when(branchRepository.findBranchById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> branchService.getBranch(99L, null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");
    }

    private User user(Long id, String username) {
        User user = new User(username, "hash", username + "@example.com", "EE");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Root root(Long id, String title, User author) {
        Root root = new Root(title, title + " description", 0, author);
        ReflectionTestUtils.setField(root, "id", id);
        return root;
    }

    private Branch branch(
            Long id,
            Root root,
            User author,
            String title,
            String description,
            int commentsCount,
            int rating,
            String tags,
            boolean containsPhoto,
            String photoUrl,
            Instant createdAt,
            Instant updatedAt
    ) {
        Branch branch = new Branch(
                root, author, title, description, commentsCount, rating,
                tags, containsPhoto, photoUrl
        );
        ReflectionTestUtils.setField(branch, "id", id);
        ReflectionTestUtils.setField(branch, "createdAt", createdAt);
        ReflectionTestUtils.setField(branch, "updatedAt", updatedAt);
        return branch;
    }
}
