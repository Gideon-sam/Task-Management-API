package com.growfin.taskapi.service;

import com.growfin.taskapi.exception.InvalidRequestException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

/**
 * Checks the "sort" URL parameter against a list of allowed fields.
 * <p>
 * Without this, ?sort=password would reach the database and fail with a 500.
 * With it, the client gets a clear 400 that lists the fields it may sort by.
 */
final class SortValidator {

    private SortValidator() {
    }

    static void validate(Pageable pageable, Set<String> allowedFields) {
        for (Sort.Order order : pageable.getSort()) {
            if (!allowedFields.contains(order.getProperty())) {
                throw new InvalidRequestException("Cannot sort by '" + order.getProperty()
                        + "'. Allowed sort fields: " + allowedFields);
            }
        }
    }
}
