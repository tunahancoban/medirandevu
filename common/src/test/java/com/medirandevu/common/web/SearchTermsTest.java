package com.medirandevu.common.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SearchTermsTest {

    @Test
    void emptyMeansNoSearch() {
        assertThat(SearchTerms.normalize(null)).isEmpty();
        assertThat(SearchTerms.normalize("   ")).isEmpty();
    }

    @Test
    void trimsAndLowerCases() {
        assertThat(SearchTerms.normalize("  Ayşe ")).isEqualTo("ayşe");
    }

    @Test
    void foldsEveryTurkishI() {
        assertThat(SearchTerms.normalize("YILMAZ")).isEqualTo("yilmaz");
        assertThat(SearchTerms.normalize("İsmail")).isEqualTo("ismail");
        assertThat(SearchTerms.normalize("IŞIK")).isEqualTo("işik");   // only the i letters are folded
    }

    @Test
    void escapesLikeWildcards() {
        assertThat(SearchTerms.normalize("50%_x\\")).isEqualTo("50\\%\\_x\\\\");
    }
}
