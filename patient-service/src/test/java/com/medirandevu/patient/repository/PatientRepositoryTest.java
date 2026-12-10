package com.medirandevu.patient.repository;

import com.medirandevu.patient.entity.BloodType;
import com.medirandevu.patient.entity.Gender;
import com.medirandevu.patient.entity.Patient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs against the real PostgreSQL schema created by Flyway (V1__create_patients.sql), so the
 * UNIQUE / NOT NULL constraints and enum columns are checked as they are in production.
 * Every test runs in a transaction that is rolled back, and uses user ids far from real data.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PatientRepositoryTest {

    private static final long USER = 900_001L;
    private static final long OTHER_USER = 900_002L;
    private static final LocalDate BIRTH = LocalDate.of(1990, 5, 17);

    @Autowired PatientRepository repository;
    @Autowired TestEntityManager em;

    private static Patient.PatientBuilder patient(long userId) {
        return Patient.builder().userId(userId)
                .firstName("Ayşe").lastName("Yılmaz").birthDate(BIRTH)
                .gender(Gender.FEMALE).phone("5551234567").bloodType(BloodType.A_POSITIVE);
    }

    // ---------- findByUserId / existsByUserId ----------

    @Test
    void findByUserId_returnsTheUsersProfile() {
        Patient saved = repository.saveAndFlush(patient(USER).build());
        repository.saveAndFlush(patient(OTHER_USER).firstName("Fatma").build());
        em.clear();

        assertThat(repository.findByUserId(USER))
                .hasValueSatisfying(p -> {
                    assertThat(p.getId()).isEqualTo(saved.getId());
                    assertThat(p.getFirstName()).isEqualTo("Ayşe");
                });
    }

    @Test
    void findByUserId_withoutProfileIsEmpty() {
        assertThat(repository.findByUserId(USER)).isEmpty();
    }

    @Test
    void existsByUserId_reflectsWhetherAProfileExists() {
        assertThat(repository.existsByUserId(USER)).isFalse();

        repository.saveAndFlush(patient(USER).build());

        assertThat(repository.existsByUserId(USER)).isTrue();
        assertThat(repository.existsByUserId(OTHER_USER)).isFalse();
    }

    // ---------- mapping ----------

    @Test
    void save_assignsIdAndTimestampsAndRoundTripsAllFields() {
        Patient saved = repository.saveAndFlush(patient(USER).build());
        em.clear();

        Patient loaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getId()).isNotNull();
        assertThat(loaded.getUserId()).isEqualTo(USER);
        assertThat(loaded.getBirthDate()).isEqualTo(BIRTH);
        assertThat(loaded.getGender()).isEqualTo(Gender.FEMALE);
        assertThat(loaded.getPhone()).isEqualTo("5551234567");
        assertThat(loaded.getBloodType()).isEqualTo(BloodType.A_POSITIVE);
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
    }

    @Test
    void enumsAreStoredByName() {
        Patient saved = repository.saveAndFlush(patient(USER).bloodType(BloodType.AB_NEGATIVE).build());

        Object[] row = (Object[]) em.getEntityManager()
                .createNativeQuery("SELECT gender, blood_type FROM patients WHERE id = :id")
                .setParameter("id", saved.getId())
                .getSingleResult();

        // Stored as the enum name, not the "AB-" label or the ordinal
        assertThat(row).containsExactly("FEMALE", "AB_NEGATIVE");
    }

    @Test
    void bloodTypeIsOptionalInTheDatabase() {
        Patient saved = repository.saveAndFlush(patient(USER).bloodType(null).build());
        em.clear();

        assertThat(repository.findById(saved.getId()).orElseThrow().getBloodType()).isNull();
    }

    @Test
    void update_isPersistedByDirtyChecking() {
        Patient saved = repository.saveAndFlush(patient(USER).build());

        saved.setPhone("5559876543");
        em.flush();
        em.clear();

        Patient loaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getPhone()).isEqualTo("5559876543");
        assertThat(loaded.getUpdatedAt()).isAfterOrEqualTo(loaded.getCreatedAt());
    }

    // ---------- constraints ----------

    @Test
    void secondProfileForTheSameUserIsRejected() {
        repository.saveAndFlush(patient(USER).build());

        assertThatThrownBy(() -> repository.saveAndFlush(patient(USER).firstName("Fatma").build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void requiredColumnsAreEnforced() {
        assertThatThrownBy(() -> repository.saveAndFlush(patient(USER).phone(null).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------- search ----------

    @Test
    void search_matchesFullNameCaseInsensitivelyAndPhone() {
        repository.saveAndFlush(patient(USER).firstName("Ayşe").lastName("Yılmaz").phone("5551112233").build());
        repository.saveAndFlush(patient(OTHER_USER).firstName("Mehmet").lastName("Işık").phone("5554445566").build());

        // The service folds every Turkish i to "i" before searching.
        // Only our two rows are checked: the local database may hold other patients too.
        assertThat(matches("ayşe yil")).contains(USER).doesNotContain(OTHER_USER);
        assertThat(matches("yilmaz")).contains(USER).doesNotContain(OTHER_USER);
        assertThat(matches("işik")).contains(OTHER_USER).doesNotContain(USER);
        assertThat(matches("5554445566")).contains(OTHER_USER).doesNotContain(USER);
    }

    private java.util.List<Long> matches(String term) {
        return repository.search(term, org.springframework.data.domain.PageRequest.of(0, 50,
                        org.springframework.data.domain.Sort.by("lastName"))).getContent().stream()
                .map(Patient::getUserId)
                .toList();
    }

    @Test
    void search_treatsEscapedWildcardsLiterally() {
        repository.saveAndFlush(patient(USER).firstName("Ayşe").build());

        // "\\%" is a literal percent sign, which no name contains
        assertThat(matches("\\%")).doesNotContain(USER);
    }

    @Test
    void search_returnsOnlyTheRequestedPage() {
        repository.saveAndFlush(patient(USER).firstName("Ayşe").lastName("Zzsayfa").build());
        repository.saveAndFlush(patient(OTHER_USER).firstName("Fatma").lastName("Zzsayfa").build());
        var byFirstName = org.springframework.data.domain.Sort.by("firstName").and(org.springframework.data.domain.Sort.by("id"));

        var first = repository.search("zzsayfa", org.springframework.data.domain.PageRequest.of(0, 1, byFirstName));
        var second = repository.search("zzsayfa", org.springframework.data.domain.PageRequest.of(1, 1, byFirstName));

        assertThat(first.getContent()).extracting(Patient::getUserId).containsExactly(USER);
        assertThat(second.getContent()).extracting(Patient::getUserId).containsExactly(OTHER_USER);
        // the total counts every match, not only the page
        assertThat(first.getTotalElements()).isEqualTo(2);
        assertThat(first.getTotalPages()).isEqualTo(2);
    }
}
