package com.example.demo.leaf;

import com.example.demo.branch.Branch;
import com.example.demo.branch.BranchRepository;
import com.example.demo.leaf.dto.request.CreateLeafRequest;
import com.example.demo.leaf.dto.request.EditLeafRequest;
import com.example.demo.leaf.dto.request.UniqueLeaf;
import com.example.demo.leaf.dto.response.DeleteLeafResponse;
import com.example.demo.leaf.dto.response.GetAllLeaves;
import com.example.demo.leaf.dto.response.LeafResponse;
import com.example.demo.messaging.LeafLike;
import com.example.demo.messaging.LeafLikeRepository;
import com.example.demo.outbox.OutboxEventService;
import com.example.demo.pagination.PublicPageRequest;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.User;
import com.example.demo.user.UserRepository;
import com.example.demo.user.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class LeafService {

    private final LeafRepository leafRepository;
    private final BranchRepository branchRepository;
    private final UserService userService;
    private final UserRepository userRepository;
    private final LeafLikeRepository leafLikeRepository;
    private final OutboxEventService outboxEventService;
    private final SocialActorLock socialActorLock;

    public LeafService(
            LeafRepository leafRepository,
            BranchRepository branchRepository,
            UserService userService,
            UserRepository userRepository,
            LeafLikeRepository leafLikeRepository,
            OutboxEventService outboxEventService,
            SocialActorLock socialActorLock
    ) {
        this.leafRepository = leafRepository;
        this.branchRepository = branchRepository;
        this.userService = userService;
        this.userRepository = userRepository;
        this.leafLikeRepository = leafLikeRepository;
        this.outboxEventService = outboxEventService;
        this.socialActorLock = socialActorLock;
    }

    @Transactional
    public LeafResponse createLeaf(CreateLeafRequest request, Long userId) {
        socialActorLock.acquire(userId);
        User user = getVerifiedUser(userId);
        Branch branch = getBranchForUpdate(request.branchId());

        verifyLeafUnique(request, user, branch);

        Leaf leaf = new Leaf(branch, user, request.commentary(), 0);
        leafRepository.saveAndFlush(leaf);

        adjustBranchComments(branch.getId(), 1);
        adjustUserComments(user.getId(), 1);

        return toResponse(leaf, false);
    }

    @Transactional
    public LeafResponse editLeaf(Long leafId, EditLeafRequest request, Long userId) {
        User user = getVerifiedUser(userId);
        Leaf leaf = getOwnedLeafForUpdate(leafId, user);
        Branch previousBranch = leaf.getBranch();
        Branch targetBranch = lockTargetBranch(previousBranch, request.branchId());

        boolean changed = !leaf.getCommentary().equals(request.commentary())
                || !Objects.equals(previousBranch.getId(), targetBranch.getId());

        if (changed) {
            verifyLeafUnique(request, user, targetBranch);
        }

        if (!Objects.equals(previousBranch.getId(), targetBranch.getId())) {
            moveLeafBetweenBranches(previousBranch.getId(), targetBranch.getId());
            leaf.setBranch(targetBranch);
        }

        leaf.changeCommentary(request.commentary());
        return toResponse(leaf, isLikedBy(leaf.getId(), userId));
    }

    @Transactional
    public void likeLeaf(Long leafId, Long userId) {
        socialActorLock.acquire(userId);
        User user = getVerifiedUser(userId);
        Leaf leaf = getLeafForUpdate(leafId);

        rejectSelfLike(leaf.getUser().getId(), user.getId());

        try {
            leafLikeRepository.saveAndFlush(new LeafLike(leaf, user));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Leaf already liked"
            );
        }

        if (leafRepository.incrementRating(leafId) != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Leaf rating limit reached"
            );
        }
        adjustHelpfulMarks(leaf.getUser().getId(), 1);

        outboxEventService.saveLeafLikedEvent(
                leafId,
                leaf.getBranch().getId(),
                user.getId()
        );
    }

    @Transactional
    public void unlikeLeaf(Long leafId, Long userId) {
        socialActorLock.acquire(userId);
        User user = getVerifiedUser(userId);
        Leaf leaf = getLeafForUpdate(leafId);

        if (leafLikeRepository.deleteLike(leafId, user.getId()) != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Leaf is not liked"
            );
        }

        if (leafRepository.decrementRating(leafId) != 1) {
            throw new IllegalStateException("Leaf rating is inconsistent with likes");
        }
        adjustHelpfulMarks(leaf.getUser().getId(), -1);

        outboxEventService.saveLeafUnlikedEvent(
                leafId,
                leaf.getBranch().getId(),
                user.getId()
        );
    }

    @Transactional
    public DeleteLeafResponse deleteLeaf(Long leafId, Long userId) {
        User user = getVerifiedUser(userId);
        Leaf leaf = getOwnedLeafForUpdate(leafId, user);

        String commentary = leaf.getCommentary();
        Long authorId = leaf.getUser().getId();
        Long branchId = leaf.getBranch().getId();

        int deletedLikes = leafLikeRepository.deleteAllByLeafId(leafId);
        adjustHelpfulMarks(authorId, -deletedLikes);

        leafRepository.delete(leaf);
        adjustBranchComments(branchId, -1);
        adjustUserComments(authorId, -1);

        return new DeleteLeafResponse(
                "Leaf: " + commentary + " deleted successfully"
        );
    }

    @Transactional(readOnly = true)
    public GetAllLeaves getLeaves(
            Long branchId,
            Long viewerUserId,
            int page,
            int size
    ) {
        if (!branchRepository.existsById(branchId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Branch not found"
            );
        }

        Page<Leaf> leavesPage = leafRepository
                .findAllByBranch_IdOrderByCreatedAtAscIdAsc(
                        branchId,
                        PublicPageRequest.of(page, size)
                );
        List<Leaf> leaves = leavesPage.getContent();
        Set<Long> likedLeafIds = likedLeafIds(leaves, viewerUserId);

        return new GetAllLeaves(
                leaves.stream()
                        .map(leaf -> toResponse(
                                leaf,
                                likedLeafIds.contains(leaf.getId())
                        ))
                        .toList(),
                leavesPage.getNumber(),
                leavesPage.getSize(),
                leavesPage.getTotalElements(),
                leavesPage.getTotalPages(),
                leavesPage.hasNext()
        );
    }

    private Leaf getOwnedLeafForUpdate(Long leafId, User user) {
        Leaf leaf = getLeafForUpdate(leafId);

        if (!Objects.equals(leaf.getUser().getId(), user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No access to leaf"
            );
        }

        return leaf;
    }

    private Leaf getLeafForUpdate(Long leafId) {
        return leafRepository.findByIdForUpdate(leafId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Leaf not found"
                ));
    }

    private Branch getBranchForUpdate(Long branchId) {
        return branchRepository.findBranchByIdForUpdate(branchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found"
                ));
    }

    private Branch lockTargetBranch(Branch previousBranch, Long targetBranchId) {
        if (Objects.equals(previousBranch.getId(), targetBranchId)) {
            return previousBranch;
        }

        Long firstId = Math.min(previousBranch.getId(), targetBranchId);
        Long secondId = Math.max(previousBranch.getId(), targetBranchId);
        Branch first = getBranchForUpdate(firstId);
        Branch second = getBranchForUpdate(secondId);

        return Objects.equals(first.getId(), targetBranchId) ? first : second;
    }

    private void moveLeafBetweenBranches(Long previousBranchId, Long targetBranchId) {
        if (previousBranchId < targetBranchId) {
            adjustBranchComments(previousBranchId, -1);
            adjustBranchComments(targetBranchId, 1);
        } else {
            adjustBranchComments(targetBranchId, 1);
            adjustBranchComments(previousBranchId, -1);
        }
    }

    private User getVerifiedUser(Long userId) {
        User user = userService.validateUserById(userId);

        if (!user.isEmailVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Verify your email first"
            );
        }

        return user;
    }

    private void verifyLeafUnique(UniqueLeaf request, User user, Branch branch) {
        if (leafRepository.existsByCommentaryAndUserAndBranch(
                request.commentary(),
                user,
                branch
        )) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Leaf already exists with this commentary"
            );
        }
    }

    private void rejectSelfLike(Long authorId, Long userId) {
        if (Objects.equals(authorId, userId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You cannot like your own leaf"
            );
        }
    }

    private Set<Long> likedLeafIds(List<Leaf> leaves, Long viewerUserId) {
        if (viewerUserId == null || leaves.isEmpty()) {
            return Set.of();
        }

        return leafLikeRepository.findLikedLeafIds(
                viewerUserId,
                leaves.stream().map(Leaf::getId).toList()
        );
    }

    private boolean isLikedBy(Long leafId, Long viewerUserId) {
        return viewerUserId != null
                && leafLikeRepository.existsByLeaf_IdAndUser_Id(
                        leafId,
                        viewerUserId
                );
    }

    private void adjustBranchComments(Long branchId, int delta) {
        if (delta != 0 && branchRepository.adjustCommentsCount(branchId, delta) != 1) {
            throw new IllegalStateException("Unable to update Branch comments count");
        }
    }

    private void adjustUserComments(Long userId, long delta) {
        if (delta != 0 && userRepository.adjustMessages(userId, delta) != 1) {
            throw new IllegalStateException("Unable to update profile comments count");
        }
    }

    private void adjustHelpfulMarks(Long userId, long delta) {
        if (delta != 0 && userRepository.adjustCommends(userId, delta) != 1) {
            throw new IllegalStateException("Unable to update helpful marks");
        }
    }

    private LeafResponse toResponse(Leaf leaf, boolean likedByCurrentUser) {
        return new LeafResponse(
                leaf.getId(),
                leaf.getBranch().getId(),
                leaf.getUser().getUsername(),
                leaf.getBranch().getTitle(),
                leaf.getCommentary(),
                leaf.getRating(),
                likedByCurrentUser,
                leaf.getCreatedAt(),
                leaf.getUpdatedAt()
        );
    }
}
