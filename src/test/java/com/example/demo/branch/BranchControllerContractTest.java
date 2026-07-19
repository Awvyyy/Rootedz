package com.example.demo.branch;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class BranchControllerContractTest {

    @Test
    void likeEndpoint_isPostToRestfulPathAndReturnsNoContent() throws Exception {
        Method method = BranchController.class.getMethod(
                "likeBranch",
                Long.class,
                Jwt.class
        );

        assertThat(method.getAnnotation(PostMapping.class).value())
                .containsExactly("/{branchId}/like");
        assertThat(method.getAnnotation(ResponseStatus.class).value())
                .isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void unlikeEndpoint_isDeleteOnSameRestfulPathAndReturnsNoContent() throws Exception {
        Method method = BranchController.class.getMethod(
                "unlikeBranch",
                Long.class,
                Jwt.class
        );

        assertThat(method.getAnnotation(DeleteMapping.class).value())
                .containsExactly("/{branchId}/like");
        assertThat(method.getAnnotation(ResponseStatus.class).value())
                .isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void controllerPassesAuthenticatedSubjectToService() {
        BranchService service = mock(BranchService.class);
        BranchController controller = new BranchController(service);
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("7")
                .build();

        controller.likeBranch(42L, jwt);
        controller.unlikeBranch(42L, jwt);

        verify(service).likeBranch(42L, 7L);
        verify(service).unlikeBranch(42L, 7L);
    }
}
