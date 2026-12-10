package com.medirandevu.doctor_service.repository;

import com.medirandevu.doctor_service.entity.Department;
import com.medirandevu.doctor_service.entity.Doctor;
import com.medirandevu.doctor_service.entity.TimeOff;
import org.junit.jupiter.api.BeforeEach;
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
 * Runs against the real PostgreSQL schema from Flyway (V3__create_doctor_time_off.sql), so the
 * UNIQUE constraint and the cascade are checked as in production. Every test is rolled back and
 * uses its own department and doctors (user ids far from real data).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TimeOffRepositoryTest {

    private static final LocalDate DAY = LocalDate.of(2098, 5, 4);

    @Autowired TimeOffRepository repository;
    @Autowired TestEntityManager em;

    private Doctor doctor;
    private Doctor otherDoctor;

    @BeforeEach
    void setUp() {
        Department department = em.persist(Department.builder().name("Test bölümü 920001").build());
        doctor = em.persist(doctor(920_001L, department));
        otherDoctor = em.persist(doctor(920_002L, department));
        em.flush();
    }

    private static Doctor doctor(long userId, Department department) {
        return Doctor.builder().userId(userId).department(department)
                .firstName("Test").lastName("Doktor").title("Dr.").build();
    }

    private TimeOff close(Doctor d, LocalDate day) {
        return repository.saveAndFlush(TimeOff.builder().doctor(d).offDate(day).reason("İzin").build());
    }

    @Test
    void existsByDoctorIdAndOffDate_isPerDoctorAndPerDay() {
        close(doctor, DAY);

        assertThat(repository.existsByDoctorIdAndOffDate(doctor.getId(), DAY)).isTrue();
        assertThat(repository.existsByDoctorIdAndOffDate(doctor.getId(), DAY.plusDays(1))).isFalse();
        assertThat(repository.existsByDoctorIdAndOffDate(otherDoctor.getId(), DAY)).isFalse();
    }

    @Test
    void findFromDate_isOrderedAndSkipsEarlierDaysAndOtherDoctors() {
        close(doctor, DAY.plusDays(3));
        close(doctor, DAY.minusDays(1));
        close(doctor, DAY);
        close(otherDoctor, DAY.plusDays(1));

        assertThat(repository.findAllByDoctorIdAndOffDateGreaterThanEqualOrderByOffDateAsc(doctor.getId(), DAY))
                .extracting(TimeOff::getOffDate)
                .containsExactly(DAY, DAY.plusDays(3));
    }

    @Test
    void findBetween_includesBothEnds() {
        close(doctor, DAY);
        close(doctor, DAY.plusDays(2));
        close(doctor, DAY.plusDays(3));

        assertThat(repository.findAllByDoctorIdAndOffDateBetween(doctor.getId(), DAY, DAY.plusDays(2)))
                .extracting(TimeOff::getOffDate)
                .containsExactlyInAnyOrder(DAY, DAY.plusDays(2));
    }

    @Test
    void sameDayCannotBeClosedTwice() {
        close(doctor, DAY);

        assertThatThrownBy(() -> close(doctor, DAY)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deleteReturnsHowManyDaysWereOpened() {
        close(doctor, DAY);
        close(otherDoctor, DAY);

        assertThat(repository.deleteByDoctorIdAndOffDate(doctor.getId(), DAY)).isEqualTo(1);
        assertThat(repository.deleteByDoctorIdAndOffDate(doctor.getId(), DAY)).isZero();
        // the other doctor's day stays closed
        assertThat(repository.existsByDoctorIdAndOffDate(otherDoctor.getId(), DAY)).isTrue();
    }

    @Test
    void closedDaysAreDeletedWithTheDoctor() {
        close(doctor, DAY);
        em.clear();

        em.getEntityManager().createNativeQuery("DELETE FROM doctors WHERE id = :id")
                .setParameter("id", doctor.getId()).executeUpdate();

        assertThat(repository.existsByDoctorIdAndOffDate(doctor.getId(), DAY)).isFalse();
    }
}
