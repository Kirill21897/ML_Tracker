package com.mltracker.app.web;

import java.util.List;
import java.util.stream.IntStream;

/** Server-side pagination of an in-memory list (1-based page numbers). */
public record Page<T>(List<T> items, int page, int size, int total) {

    public static <T> Page<T> of(List<T> all, int requestedPage, int size) {
        int pages = Math.max(1, (all.size() + size - 1) / size);
        int page = Math.min(Math.max(1, requestedPage), pages);
        int from = (page - 1) * size;
        int to = Math.min(all.size(), from + size);
        return new Page<>(all.subList(from, to), page, size, all.size());
    }

    public int pages() {
        return Math.max(1, (total + size - 1) / size);
    }

    public int first() {
        return total == 0 ? 0 : (page - 1) * size + 1;
    }

    public int last() {
        return Math.min(total, page * size);
    }

    public boolean hasPrevious() {
        return page > 1;
    }

    public boolean hasNext() {
        return page < pages();
    }

    public List<Integer> numbers() {
        return IntStream.rangeClosed(1, pages()).boxed().toList();
    }
}
