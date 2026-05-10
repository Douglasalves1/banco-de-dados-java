package com.example.util;

import java.util.List;

/** Resultado paginado imutável. */
public record Page<T>(
        List<T> content,
        long totalElements,
        int totalPages,
        int currentPage,
        int pageSize,
        boolean hasNext,
        boolean hasPrevious
) {
    public static <T> Page<T> of(List<T> content, long totalElements, PageRequest request) {
        int totalPages = (int) Math.ceil((double) totalElements / request.size());
        return new Page<>(
                content,
                totalElements,
                totalPages,
                request.page(),
                request.size(),
                request.page() < totalPages - 1,
                request.page() > 0
        );
    }

    public boolean isEmpty() { return content.isEmpty(); }
}

