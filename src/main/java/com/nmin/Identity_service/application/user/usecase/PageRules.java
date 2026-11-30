package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.domain.user.exception.UserDomainException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;

/** Shared pagination limits for the admin list RPCs. */
final class PageRules {

    static final int MAX_PAGE_SIZE = 100;

    private PageRules() {
    }

    static void validate(int page, int size) {
        if (page < 0) {
            throw new UserDomainException(UserErrorCode.INVALID_PAGE_NUMBER, "page=" + page);
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new UserDomainException(UserErrorCode.INVALID_PAGE_SIZE, "size=" + size);
        }
    }
}
