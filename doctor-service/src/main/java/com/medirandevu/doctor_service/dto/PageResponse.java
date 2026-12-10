package com.medirandevu.doctor_service.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/** Stable JSON for a page of results (Spring's Page has no stable serialized form). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
