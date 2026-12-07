package com.growfin.taskapi.dto.response;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * One page of results, plus what a UI needs to show "page 2 of 7".
 * <p>
 * We return this simple record instead of Spring's own Page object, because
 * Page's JSON format is a Spring internal that can change between versions.
 * This format is our API contract and never changes by accident.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
