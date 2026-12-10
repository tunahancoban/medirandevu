package com.medirandevu.patient.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Stable JSON for a page of results: {content, page, size, totalElements, totalPages}, the shape
 * the frontend reads (doctor-service uses the same). Spring's Page has no stable serialized form.
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
