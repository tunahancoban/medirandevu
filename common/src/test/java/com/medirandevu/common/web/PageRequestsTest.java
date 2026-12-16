package com.medirandevu.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageRequestsTest {

    private static final Map<String, String> SORTABLE = Map.of(
            "id", "id",
            "lastName", "lastName",
            "department", "department.name");

    @Test
    void sortsByIdOnlyWhenIdIsAsked() {
        Pageable p = PageRequests.of(2, 10, "id", true, SORTABLE);

        assertThat(p.getPageNumber()).isEqualTo(2);
        assertThat(p.getPageSize()).isEqualTo(10);
        assertThat(p.getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "id"));
    }

    @Test
    void addsIdAsTieBreakerInTheSameDirection() {
        Pageable p = PageRequests.of(0, 10, "lastName", false, SORTABLE);

        assertThat(p.getSort()).isEqualTo(
                Sort.by(Sort.Direction.DESC, "lastName").and(Sort.by(Sort.Direction.DESC, "id")));
    }

    @Test
    void mapsTheParameterToTheEntityProperty() {
        assertThat(PageRequests.of(0, 10, "department", true, SORTABLE).getSort().getOrderFor("department.name"))
                .isNotNull();
    }

    @Test
    void clampsPageAndSize() {
        assertThat(PageRequests.of(-3, 500, "id", true, SORTABLE))
                .extracting(Pageable::getPageNumber, Pageable::getPageSize)
                .containsExactly(0, PageRequests.MAX_PAGE_SIZE);
        assertThat(PageRequests.of(0, 0, "id", true, SORTABLE).getPageSize()).isEqualTo(1);
    }

    @Test
    void unknownSortFieldIsRejected() {
        assertThatThrownBy(() -> PageRequests.of(0, 10, "passwordHash", true, SORTABLE))
                .isInstanceOf(InvalidPageRequestException.class)
                .hasMessageContaining("passwordHash");
    }
}
