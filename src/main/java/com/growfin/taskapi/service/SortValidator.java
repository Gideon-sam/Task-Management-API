package com.growfin.taskapi.service;

import com.growfin.taskapi.exception.InvalidRequestException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;
import java.util.TreeSet;

/**
 * Checks the "sort" query parameter against an allow-list.
 * <p>
 * Without this, ?sort=doesNotExist would reach Hibernate and fail with a 500.
 * With it, the client gets a clear 400 listing the fields it may sort by.
 */
final class SortValidator {

    private SortValidator() {
    }

    static void validate(Pageable pageable, Set<String> allowedFields) {
        for (Sort.Order order : pageable.getSort()) {
            if (!allowedFields.contains(order.getProperty())) {
                throw new InvalidRequestException("Cannot sort by '" + order.getProperty()
                        + "'. Allowed sort fields: " + new TreeSet<>(allowedFields));
            }
        }
    }
}
