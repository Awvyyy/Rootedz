package com.example.demo.validation;

import com.example.demo.branch.dto.request.CreateBranchRequest;
import com.example.demo.root.dto.request.CreateRootRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PathTitleValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"bad/title", "bad\\title", "bad?title", "bad#title", "bad\ntitle"})
    void rootRejectsCharactersThatCannotRoundTripThroughPathEndpoints(String title) {
        CreateRootRequest request = new CreateRootRequest(title, "Description");

        assertThat(validator.validate(request))
                .anySatisfy(violation ->
                        assertThat(violation.getPropertyPath().toString())
                                .isEqualTo("title")
                );
    }

    @Test
    void titlesAreTrimmedAndSafeTitlesRemainValid() {
        CreateRootRequest root = new CreateRootRequest("  Product Design  ", "  About  ");
        CreateBranchRequest branch = new CreateBranchRequest(
                "  First steps  ",
                "  Body  ",
                "  Product Design  ",
                " design ",
                " https://example.com/image.png "
        );

        assertThat(root.title()).isEqualTo("Product Design");
        assertThat(root.description()).isEqualTo("About");
        assertThat(branch.title()).isEqualTo("First steps");
        assertThat(branch.rootTitle()).isEqualTo("Product Design");
        assertThat(validator.validate(root)).isEmpty();
        assertThat(validator.validate(branch)).isEmpty();
    }
}
