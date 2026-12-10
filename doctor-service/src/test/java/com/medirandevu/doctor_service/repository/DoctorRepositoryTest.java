package com.medirandevu.doctor_service.repository;

import com.medirandevu.doctor_service.entity.Department;
import com.medirandevu.doctor_service.entity.Doctor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DoctorRepository.search against the real PostgreSQL schema. The local database may hold real
 * doctors, so every check is limited to the test's own departments (rolled back afterwards).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class DoctorRepositoryTest {

    @Autowired DoctorRepository repository;
    @Autowired TestEntityManager em;

    private Department eye;
    private Department heart;
    private Doctor ayse, mehmet, zeynep, passive;

    @BeforeEach
    void setUp() {
        eye = em.persist(Department.builder().name("Test Göz 930001").build());
        heart = em.persist(Department.builder().name("Test Kalp 930001").build());
        ayse = em.persist(doctor(930_001L, eye, "Ayşe", "Yılmaz", true));
        mehmet = em.persist(doctor(930_002L, eye, "Mehmet", "Işık", true));
        zeynep = em.persist(doctor(930_003L, heart, "Zeynep", "Acar", true));
        passive = em.persist(doctor(930_004L, eye, "Pasif", "Doktor", false));
        em.flush();
        em.clear();
    }

    private static Doctor doctor(long userId, Department d, String first, String last, boolean active) {
        return Doctor.builder().userId(userId).department(d)
                .firstName(first).lastName(last).title("Dr.").active(active).build();
    }

    private static Pageable firstPage(String property) {
        Sort sort = Sort.by(property);
        return PageRequest.of(0, 50, property.equals("id") ? sort : sort.and(Sort.by("id")));
    }

    // term as DoctorServiceImpl prepares it: every Turkish i folded to "i", lower-case, wildcards escaped
    private List<Long> ids(Long departmentId, String term, boolean activeOnly, String property) {
        return repository.search(departmentId, term, activeOnly, firstPage(property))
                .getContent().stream()
                .map(Doctor::getId)
                .filter(id -> List.of(ayse.getId(), mehmet.getId(), zeynep.getId(), passive.getId()).contains(id))
                .toList();
    }

    @Test
    void publicListShowsActiveDoctorsOfTheDepartment() {
        assertThat(ids(eye.getId(), "", true, "lastName")).containsExactly(mehmet.getId(), ayse.getId());
    }

    @Test
    void adminListIncludesInactiveDoctors() {
        assertThat(ids(eye.getId(), "", false, "lastName"))
                .containsExactly(passive.getId(), mehmet.getId(), ayse.getId());
    }

    @Test
    void searchMatchesFullNameAndEveryTurkishI() {
        // Names are folded in the query: "Yılmaz" -> "yilmaz", "Işık" -> "işik"
        assertThat(ids(null, "ayşe yil", true, "id")).containsExactly(ayse.getId());
        assertThat(ids(null, "yilmaz", true, "id")).containsExactly(ayse.getId());
        assertThat(ids(null, "işik", true, "id")).containsExactly(mehmet.getId());
        assertThat(ids(null, "pasif", true, "id")).isEmpty();
        assertThat(ids(null, "pasif", false, "id")).containsExactly(passive.getId());
    }

    @Test
    void searchTreatsWildcardsLiterally() {
        assertThat(ids(null, "\\%", false, "id")).isEmpty();
    }

    @Test
    void sortsByDepartmentNameThenId() {
        // "Test Göz ..." < "Test Kalp ..."; inside a department by id
        assertThat(ids(null, "", true, "department.name"))
                .containsExactly(ayse.getId(), mehmet.getId(), zeynep.getId());
    }

    @Test
    void pagesCountTheFilteredRowsAndLoadTheDepartment() {
        Sort byLastName = Sort.by("lastName").and(Sort.by("id"));
        Page<Doctor> first = repository.search(eye.getId(), "", false, PageRequest.of(0, 2, byLastName));
        Page<Doctor> second = repository.search(eye.getId(), "", false, PageRequest.of(1, 2, byLastName));

        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getTotalPages()).isEqualTo(2);
        assertThat(first.getContent()).extracting(Doctor::getId).containsExactly(passive.getId(), mehmet.getId());
        assertThat(second.getContent()).extracting(Doctor::getId).containsExactly(ayse.getId());
        // fetched with the doctor (entity graph): reading it needs no extra query / open session
        assertThat(first.getContent().getFirst().getDepartment().getName()).isEqualTo("Test Göz 930001");
    }
}
