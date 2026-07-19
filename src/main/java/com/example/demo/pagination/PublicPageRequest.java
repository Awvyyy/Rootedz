package com.example.demo.pagination;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class PublicPageRequest {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 25;
    public static final int MAX_PAGE = 1_000;
    public static final int MAX_SIZE = 100;

    private PublicPageRequest() {
    }

    public static Pageable of(int page, int size) {
        if (page < 0 || page > MAX_PAGE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page must be between 0 and " + MAX_PAGE
            );
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and " + MAX_SIZE
            );
        }

        return PageRequest.of(page, size);
    }
}
