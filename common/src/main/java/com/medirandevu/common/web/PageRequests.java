package com.medirandevu.common.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Map;

/** Builds the Pageable of a list endpoint from its ?page=&size=&sortBy=&ascending= parameters. */
public final class PageRequests {

    // One page never holds more than this, whatever the client asks for
    public static final int MAX_PAGE_SIZE = 50;

    private PageRequests() {}

    /**
     * page >= 0, size 1..MAX_PAGE_SIZE, and ties ordered by id so paging never shows a row twice
     * or skips one.
     *
     * @param sortable the ?sortBy= values this list accepts, mapped to entity properties; anything
     *                 else is a 400 instead of a 500 from Spring Data
     */
    public static Pageable of(int page, int size, String sortBy, boolean ascending,
                              Map<String, String> sortable) {
        String property = sortable.get(sortBy);
        if (property == null) {
            throw new InvalidPageRequestException("Geçersiz sıralama alanı: " + sortBy);
        }
        Sort.Direction direction = ascending ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(direction, property);
        if (!property.equals("id")) {
            sort = sort.and(Sort.by(direction, "id"));
        }
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), sort);
    }
}
