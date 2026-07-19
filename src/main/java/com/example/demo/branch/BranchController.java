package com.example.demo.branch;

import com.example.demo.branch.dto.request.CreateBranchRequest;
import com.example.demo.branch.dto.request.UpdateBranchDescriptionRequest;
import com.example.demo.branch.dto.response.BranchResponse;
import com.example.demo.branch.dto.response.DeleteBranchResponse;
import com.example.demo.branch.dto.response.GetAllBranches;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/branch")
public class BranchController {

    private final BranchService branchService;

    public BranchController(BranchService branchService) {
        this.branchService = branchService;
    }

    @GetMapping
    public GetAllBranches getBranches(
            @RequestParam(required = false) String rootTitle,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return branchService.getBranches(
                rootTitle,
                jwt == null ? null : userIdFrom(jwt),
                page,
                size
        );
    }

    @GetMapping("/{branchId}")
    public BranchResponse getBranch(
            @PathVariable Long branchId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return branchService.getBranch(
                branchId,
                jwt == null ? null : userIdFrom(jwt)
        );
    }

    @PostMapping("/create")
    public BranchResponse createBranch(
            @Valid @RequestBody CreateBranchRequest request,
            @AuthenticationPrincipal Jwt jwt
    ){
        return branchService.createBranch(request, userIdFrom(jwt));
    }

    @PatchMapping("/update/{title}")
    public BranchResponse updateBranch(
            @PathVariable String title,
            @Valid @RequestBody UpdateBranchDescriptionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ){
        return branchService.updateBranch(
                request,
                userIdFrom(jwt),
                title
        );
    }

    @DeleteMapping("/delete/{title}")
    public DeleteBranchResponse deleteBranch(
            @PathVariable String title,
            @AuthenticationPrincipal Jwt jwt
    ){
        return branchService.deleteBranch(title, userIdFrom(jwt));
    }

    @PostMapping("/{branchId}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void likeBranch(
            @PathVariable Long branchId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        branchService.likeBranch(branchId, userIdFrom(jwt));
    }

    @DeleteMapping("/{branchId}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlikeBranch(
            @PathVariable Long branchId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        branchService.unlikeBranch(branchId, userIdFrom(jwt));
    }

    private Long userIdFrom(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
