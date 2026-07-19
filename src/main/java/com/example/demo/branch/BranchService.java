package com.example.demo.branch;

import com.example.demo.branch.dto.request.CreateBranchRequest;
import com.example.demo.branch.dto.request.UpdateBranchDescriptionRequest;
import com.example.demo.branch.dto.response.BranchResponse;
import com.example.demo.branch.dto.response.DeleteBranchResponse;
import com.example.demo.branch.dto.response.GetAllBranches;
import com.example.demo.leaf.LeafRepository;
import com.example.demo.messaging.BranchLike;
import com.example.demo.messaging.BranchLikeRepository;
import com.example.demo.pagination.PublicPageRequest;
import com.example.demo.root.Root;
import com.example.demo.root.RootRepository;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.User;
import com.example.demo.user.UserRepository;
import com.example.demo.user.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class BranchService {

    private final UserService userService;
    private final RootRepository rootRepository;
    private final BranchRepository branchRepository;
    private final LeafRepository leafRepository;
    private final BranchLikeRepository branchLikeRepository;
    private final UserRepository userRepository;
    private final SocialActorLock socialActorLock;

    public BranchService(
            UserService userService,
            RootRepository rootRepository,
            BranchRepository branchRepository,
            LeafRepository leafRepository,
            BranchLikeRepository branchLikeRepository,
            UserRepository userRepository,
            SocialActorLock socialActorLock
    ) {
        this.userService = userService;
        this.rootRepository = rootRepository;
        this.branchRepository = branchRepository;
        this.leafRepository = leafRepository;
        this.branchLikeRepository = branchLikeRepository;
        this.userRepository = userRepository;
        this.socialActorLock = socialActorLock;
    }

    @Transactional
    public BranchResponse createBranch(CreateBranchRequest request, Long userId) {
        socialActorLock.acquire(userId);
        User user = getVerifiedUser(userId);
        Root root = getRootByTitle(request.rootTitle());

        checkBranchDuplicate(request.title());

        boolean containsPhoto = StringUtils.hasText(request.photoOriginalUrl());

        Branch branch = new Branch(
                root,
                user,
                request.title(),
                request.description(),
                0,
                0,
                request.tags(),
                containsPhoto,
                request.photoOriginalUrl()
        );

        Branch savedBranch = branchRepository.save(branch);
        return toResponse(savedBranch, false);
    }

    @Transactional
    public BranchResponse updateBranch(
            UpdateBranchDescriptionRequest request,
            Long userId,
            String title
    ) {
        User user = userService.validateUserById(userId);
        Branch branch = getBranchByTitle(title);

        checkBranchOwner(branch, user);

        if (Objects.equals(branch.getDescription(), request.newDescription())) {
            return toResponse(branch, isLikedBy(branch.getId(), userId));
        }

        if (branchRepository.existsBranchByTitleAndDescription(title, request.newDescription())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Branch with this title and description already exists"
            );
        }

        branch.setDescription(request.newDescription());
        return toResponse(branch, isLikedBy(branch.getId(), userId));
    }

    @Transactional
    public DeleteBranchResponse deleteBranch(String title, Long userId) {
        User user = userService.validateUserById(userId);
        Branch branch = branchRepository.findBranchByTitleForUpdate(title)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found"
                ));

        checkBranchOwner(branch, user);

        if (leafRepository.existsByBranch_Id(branch.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Delete all leaves from this branch first"
            );
        }

        int deletedLikes = branchLikeRepository.deleteAllByBranchId(branch.getId());
        adjustHelpfulMarks(branch.getUser().getId(), -deletedLikes);
        branchRepository.delete(branch);

        return new DeleteBranchResponse(
                "Branch: " + branch.getTitle() + " deleted successfully!"
        );
    }

    @Transactional(readOnly = true)
    public GetAllBranches getBranches(
            String rootTitle,
            Long viewerUserId,
            int page,
            int size
    ) {
        var pageable = PublicPageRequest.of(page, size);
        Page<Branch> branchesPage = StringUtils.hasText(rootTitle)
                ? branchRepository.findAllByRoot_TitleOrderByCreatedAtDescIdDesc(
                        rootTitle,
                        pageable
                )
                : branchRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        List<Branch> branches = branchesPage.getContent();
        Set<Long> likedBranchIds = likedBranchIds(branches, viewerUserId);

        return new GetAllBranches(
                branches.stream()
                        .map(branch -> toResponse(
                                branch,
                                likedBranchIds.contains(branch.getId())
                        ))
                        .toList(),
                branchesPage.getNumber(),
                branchesPage.getSize(),
                branchesPage.getTotalElements(),
                branchesPage.getTotalPages(),
                branchesPage.hasNext()
        );
    }

    @Transactional(readOnly = true)
    public BranchResponse getBranch(Long branchId, Long viewerUserId) {
        Branch branch = branchRepository.findBranchById(branchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found"
                ));

        return toResponse(branch, isLikedBy(branchId, viewerUserId));
    }

    @Transactional
    public void likeBranch(Long branchId, Long userId) {
        socialActorLock.acquire(userId);
        User user = getVerifiedUser(userId);
        Branch branch = getBranchForUpdate(branchId);

        rejectSelfLike(branch.getUser().getId(), user.getId());

        try {
            branchLikeRepository.saveAndFlush(new BranchLike(branch, user));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Branch already liked"
            );
        }

        if (branchRepository.incrementRating(branchId) != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Branch rating limit reached"
            );
        }
        adjustHelpfulMarks(branch.getUser().getId(), 1);
    }

    @Transactional
    public void unlikeBranch(Long branchId, Long userId) {
        socialActorLock.acquire(userId);
        User user = getVerifiedUser(userId);
        Branch branch = getBranchForUpdate(branchId);

        if (branchLikeRepository.deleteLike(branchId, user.getId()) != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Branch is not liked"
            );
        }

        if (branchRepository.decrementRating(branchId) != 1) {
            throw new IllegalStateException("Branch rating is inconsistent with likes");
        }
        adjustHelpfulMarks(branch.getUser().getId(), -1);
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

    private Root getRootByTitle(String title) {
        return rootRepository.findByTitle(title)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Root not found"
                ));
    }

    private Branch getBranchByTitle(String title) {
        return branchRepository.findBranchByTitle(title)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found"
                ));
    }

    private Branch getBranchForUpdate(Long branchId) {
        return branchRepository.findBranchByIdForUpdate(branchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found"
                ));
    }

    private void checkBranchDuplicate(String title) {
        if (branchRepository.existsBranchByTitle(title)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Branch with this title already exists"
            );
        }
    }

    private void checkBranchOwner(Branch branch, User user) {
        if (!Objects.equals(branch.getUser().getId(), user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not allowed to update this branch"
            );
        }
    }

    private void rejectSelfLike(Long authorId, Long userId) {
        if (Objects.equals(authorId, userId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You cannot like your own branch"
            );
        }
    }

    private Set<Long> likedBranchIds(List<Branch> branches, Long viewerUserId) {
        if (viewerUserId == null || branches.isEmpty()) {
            return Set.of();
        }

        return branchLikeRepository.findLikedBranchIds(
                viewerUserId,
                branches.stream().map(Branch::getId).toList()
        );
    }

    private boolean isLikedBy(Long branchId, Long viewerUserId) {
        return viewerUserId != null
                && branchLikeRepository.existsByBranch_IdAndUser_Id(
                        branchId,
                        viewerUserId
                );
    }

    private void adjustHelpfulMarks(Long userId, long delta) {
        if (delta != 0 && userRepository.adjustCommends(userId, delta) != 1) {
            throw new IllegalStateException("Unable to update helpful marks");
        }
    }

    private BranchResponse toResponse(Branch branch, boolean likedByCurrentUser) {
        User user = branch.getUser();

        return new BranchResponse(
                branch.getId(),
                branch.getRoot().getId(),
                branch.getRoot().getTitle(),
                branch.getTitle(),
                branch.getDescription(),
                branch.getCommentsCount(),
                branch.getRating(),
                branch.getTags(),
                branch.isContainsPhoto(),
                branch.getPhotoOriginalUrl(),
                user.getUsername(),
                likedByCurrentUser,
                branch.getCreatedAt(),
                branch.getUpdatedAt()
        );
    }
}
