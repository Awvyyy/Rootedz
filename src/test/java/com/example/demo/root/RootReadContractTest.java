package com.example.demo.root;

import com.example.demo.root.dto.response.GetAllRoots;
import com.example.demo.root.dto.response.RootResponse;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.User;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RootReadContractTest {

    @Mock
    UserService userService;

    @Mock
    RootRepository rootRepository;

    @Mock
    SocialActorLock socialActorLock;

    @InjectMocks
    RootService rootService;

    @Test
    void getAllRoots_preservesRepositoryOrderAndMapsIdsAndTimestamps() {
        User author = new User("aga", "hash", "aga@example.com", "EE");
        Instant newestCreatedAt = Instant.parse("2026-07-15T12:00:00Z");
        Instant newestUpdatedAt = Instant.parse("2026-07-15T12:30:00Z");
        Instant olderCreatedAt = Instant.parse("2026-07-14T10:00:00Z");
        Instant olderUpdatedAt = Instant.parse("2026-07-14T11:00:00Z");

        Root highestRated = root(
                11L,
                "Java",
                "Java discussion",
                20,
                author,
                newestCreatedAt,
                newestUpdatedAt
        );
        Root secondHighestRated = root(
                12L,
                "Kotlin",
                "Kotlin discussion",
                10,
                author,
                olderCreatedAt,
                olderUpdatedAt
        );

        when(rootRepository.findAllByOrderByActivityRatingDescTitleAscIdAsc(
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(
                List.of(highestRated, secondHighestRated),
                PageRequest.of(1, 2),
                5
        ));

        GetAllRoots response = rootService.getAllRoots(1, 2);

        assertThat(response.roots()).containsExactly(
                new RootResponse(
                        11L,
                        "Java",
                        "Java discussion",
                        20,
                        "aga",
                        newestCreatedAt,
                        newestUpdatedAt
                ),
                new RootResponse(
                        12L,
                        "Kotlin",
                        "Kotlin discussion",
                        10,
                        "aga",
                        olderCreatedAt,
                        olderUpdatedAt
                )
        );
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(5);
        assertThat(response.totalPages()).isEqualTo(3);
        assertThat(response.hasNext()).isTrue();
        verify(rootRepository).findAllByOrderByActivityRatingDescTitleAscIdAsc(
                PageRequest.of(1, 2)
        );
    }

    @Test
    void getAllRoots_rejectsPageSizesAboveHardLimit() {
        assertThatThrownBy(() -> rootService.getAllRoots(0, 101))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400 BAD_REQUEST")
                .hasMessageContaining("between 1 and 100");

        verify(rootRepository, never())
                .findAllByOrderByActivityRatingDescTitleAscIdAsc(any());
    }

    @Test
    void getAllRoots_rejectsUnboundedPageOffsets() {
        assertThatThrownBy(() -> rootService.getAllRoots(1_001, 25))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400 BAD_REQUEST")
                .hasMessageContaining("between 0 and 1000");

        verify(rootRepository, never())
                .findAllByOrderByActivityRatingDescTitleAscIdAsc(any());
    }

    @Test
    void getRoot_mapsCompleteReadResponse() {
        User author = new User("aga", "hash", "aga@example.com", "EE");
        Instant createdAt = Instant.parse("2026-07-15T08:00:00Z");
        Instant updatedAt = Instant.parse("2026-07-15T09:00:00Z");
        Root root = root(
                21L,
                "Spring",
                "Spring discussion",
                7,
                author,
                createdAt,
                updatedAt
        );

        when(rootRepository.findByTitle("Spring")).thenReturn(Optional.of(root));

        RootResponse response = rootService.getRoot("Spring");

        assertThat(response).isEqualTo(new RootResponse(
                21L,
                "Spring",
                "Spring discussion",
                7,
                "aga",
                createdAt,
                updatedAt
        ));
    }

    private Root root(
            Long id,
            String title,
            String description,
            int activityRating,
            User author,
            Instant createdAt,
            Instant updatedAt
    ) {
        Root root = new Root(title, description, activityRating, author);
        root.setActivityRating(activityRating);
        ReflectionTestUtils.setField(root, "id", id);
        ReflectionTestUtils.setField(root, "createdAt", createdAt);
        ReflectionTestUtils.setField(root, "updatedAt", updatedAt);
        return root;
    }
}
