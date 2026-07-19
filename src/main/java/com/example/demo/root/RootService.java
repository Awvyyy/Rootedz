package com.example.demo.root;

import com.example.demo.branch.BranchRepository;
import com.example.demo.root.dto.request.CreateRootRequest;
import com.example.demo.root.dto.request.UpdateRootDescriptionRequest;
import com.example.demo.root.dto.response.DeleteRootResponse;
import com.example.demo.root.dto.response.GetAllRoots;
import com.example.demo.root.dto.response.RootResponse;
import com.example.demo.pagination.PublicPageRequest;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.User;
import com.example.demo.user.UserService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

@Service
public class RootService {

    private final UserService userService;
    private final RootRepository rootRepository;
    private final BranchRepository branchRepository;
    private final SocialActorLock socialActorLock;

    public RootService(
            UserService userService,
            RootRepository rootRepository,
            BranchRepository branchRepository,
            SocialActorLock socialActorLock
    ) {
        this.rootRepository = rootRepository;
        this.userService = userService;
        this.branchRepository = branchRepository;
        this.socialActorLock = socialActorLock;
    }

    @Transactional
    public RootResponse createRoot(CreateRootRequest request, Long userId) {
        socialActorLock.acquire(userId);
        User user = userService.validateUserById(userId);

        if (!user.isEmailVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Verify your email first"
            );
        }

        if (rootRepository.existsByTitle(request.title())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Root with this name already exists"
            );
        }

        Root root = new Root(
                request.title(),
                request.description(),
                0,
                user
        );

        rootRepository.save(root);

        return toResponse(root);
    }

    @Transactional
    public RootResponse updateRootDescription(
            String title,
            UpdateRootDescriptionRequest request,
            Long userId
    ) {
        Root root = validateRootOwnership(title, userId);

        root.changeDescription(request.newDescription());

        return toResponse(root);
    }

    @Transactional
    public DeleteRootResponse deleteRoot(String title, Long userId){
        User user = userService.validateUserById(userId);
        Root root = rootRepository.findByTitleForUpdate(title)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Root not found"
                ));
        checkRootOwner(root, user);

        if (branchRepository.existsByRoot_Id(root.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Delete all branches from this root first"
            );
        }

        rootRepository.delete(root);

        return new DeleteRootResponse(
                "Root: " + root.getTitle() + " deleted successfully"
        );
    }

    @Transactional(readOnly = true)
    public GetAllRoots getAllRoots(int page, int size){
        Page<Root> rootsPage = rootRepository
                .findAllByOrderByActivityRatingDescTitleAscIdAsc(
                        PublicPageRequest.of(page, size)
                );
        var allRoots = rootsPage
                .stream()
                .map(this::toResponse)
                .toList();
        return new GetAllRoots(
                allRoots,
                rootsPage.getNumber(),
                rootsPage.getSize(),
                rootsPage.getTotalElements(),
                rootsPage.getTotalPages(),
                rootsPage.hasNext()
        );
    }

    @Transactional(readOnly = true)
    public RootResponse getRoot(String title){
        Root root = rootRepository.findByTitle(title)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Root not found"
                ));

        return toResponse(root);
    }

    private Root validateRootOwnership(String title, Long userId) {
        User user = userService.validateUserById(userId);

        Root root = rootRepository.findByTitle(title)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Root not found"
                ));

        checkRootOwner(root, user);
        return root;
    }

    private void checkRootOwner(Root root, User user) {
        if (!Objects.equals(root.getUser().getId(), user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No access to root"
            );
        }
    }

    private RootResponse toResponse(Root root) {
        return new RootResponse(
                root.getId(),
                root.getTitle(),
                root.getDescription(),
                root.getActivityRating(),
                root.getUser().getUsername(),
                root.getCreatedAt(),
                root.getUpdatedAt()
        );
    }
}
