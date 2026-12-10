package com.medirandevu.doctor_service.repository;

import com.medirandevu.doctor_service.entity.Doctor;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DoctorRepository extends JpaRepository<Doctor, Long> {

    // Methods with @EntityGraph fetch the department in the same query, so mapping to DoctorResponse
    // doesn't trigger a lazy load (open-in-view is disabled)

    boolean existsByUserId(Long userId);
    boolean existsByIdAndActiveTrue(Long id);

    @EntityGraph(attributePaths = "department")
    Optional<Doctor> findWithDepartmentById(Long id);

    @EntityGraph(attributePaths = "department")
    Optional<Doctor> findWithDepartmentByUserId(Long userId);

    // No department fetch: used when only the doctor's id is needed
    Optional<Doctor> findByUserId(Long userId);

    /**
     * One page of doctors for the lists. {@code departmentId} null = every department,
     * {@code term} "" = no name search, {@code activeOnly} false = inactive doctors too (admin).
     * {@code term} must be prepared by DoctorServiceImpl (searchTerm): every Turkish i (I, İ, ı) is folded
     * to "i" on both sides, so "ışık", "IŞIK" and "Işık" all find "Işık".
     */
    @EntityGraph(attributePaths = "department")
    @Query("""
            select d from Doctor d
            where (:activeOnly = false or d.active = true)
              and (:departmentId is null or d.department.id = :departmentId)
              and (:term = ''
                   or lower(function('translate', concat(d.firstName, ' ', d.lastName), 'Iİı', 'iii'))
                      like concat('%', :term, '%') escape '\\')
            """)
    Page<Doctor> search(@Param("departmentId") Long departmentId,
                        @Param("term") String term,
                        @Param("activeOnly") boolean activeOnly,
                        Pageable pageable);
}