package com.example.util;

/** Parâmetros de paginação e ordenação imutáveis. */
public record PageRequest(int page, int size, String sortBy, SortDirection direction) {

    public enum SortDirection { ASC, DESC }

    public PageRequest {
        if (page < 0)  throw new IllegalArgumentException("page não pode ser negativo");
        if (size <= 0) throw new IllegalArgumentException("size deve ser > 0");
        if (size > 500) throw new IllegalArgumentException("size não pode exceder 500");
        if (sortBy == null || sortBy.isBlank()) throw new IllegalArgumentException("sortBy é obrigatório");
    }

    public static PageRequest of(int page, int size, String sortBy, SortDirection direction) {
        return new PageRequest(page, size, sortBy, direction);
    }

    /** Primeira página, decrescente, sem especificar campo. */
    public static PageRequest defaultRequest() {
        return new PageRequest(0, 20, "created_at", SortDirection.DESC);
    }

    public boolean isAscending() { return direction == SortDirection.ASC; }
}
