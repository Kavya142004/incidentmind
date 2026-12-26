package com.incidentmind.common;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/** One page of a list as the frontend expects it. Pages start with 1. */
public record PageOut<T>(List<T> items, long total, int page, int pageSize) {

    public static <E, T> PageOut<T> of(Page<E> page, Function<E, T> convert) {
        return new PageOut<>(page.map(convert).getContent(), page.getTotalElements(), page.getNumber() + 1, page.getSize());
    }

    public static PageRequest request(int page, int pageSize) {
        return PageRequest.of(Math.max(page, 1) - 1, Math.clamp(pageSize, 1, 100));
    }
}
