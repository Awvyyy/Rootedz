package com.example.demo.root;

import com.example.demo.root.dto.request.CreateRootRequest;
import com.example.demo.root.dto.request.UpdateRootDescriptionRequest;
import com.example.demo.root.dto.response.DeleteRootResponse;
import com.example.demo.root.dto.response.GetAllRoots;
import com.example.demo.root.dto.response.RootResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/root")
public class RootController {

    private final RootService rootService;
    public RootController(RootService rootService){
        this.rootService = rootService;
    }

    @PostMapping("/create")
    public RootResponse createRoot(
            @Valid @RequestBody CreateRootRequest request,
            @AuthenticationPrincipal Jwt jwt
    ){
        return rootService.createRoot(request, userIdFrom(jwt));
    }

    @PatchMapping("/update/{title}")
    public RootResponse updateRoot(
            @PathVariable String title,
            @Valid @RequestBody UpdateRootDescriptionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ){
        return rootService.updateRootDescription(
                title,
                request,
                userIdFrom(jwt)
        );
    }

    @GetMapping()
    public GetAllRoots getAllRoots(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ){
        return rootService.getAllRoots(page, size);
    }

    @GetMapping("/{title}")
    public RootResponse getRoot(@PathVariable String title){
        return rootService.getRoot(title);
    }

    @DeleteMapping("/{title}")
    public DeleteRootResponse deleteRootResponse(
            @PathVariable String title,
            @AuthenticationPrincipal Jwt jwt
    ){
        return rootService.deleteRoot(title, userIdFrom(jwt));
    }

    private Long userIdFrom(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
