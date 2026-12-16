package com.medirandevu.patient.repository;

import com.medirandevu.patient.entity.Patient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PatientRepository extends JpaRepository<Patient, Long> {
    Optional<Patient> findByUserId(Long userId);
    boolean existsByUserId(Long userId);

    // Admin search: "ayşe yıl" matches "Ayşe Yılmaz"; the phone matches on digits.
    // Every Turkish i (I, İ, ı, i) is folded to "i" before lower(), so "ışık", "IŞIK" and "Işık" all match.
    // term must already be folded the same way and have its LIKE wildcards escaped (see SearchTerms.normalize in common).
    @Query("""
            select p from Patient p
            where lower(function('translate', concat(p.firstName, ' ', p.lastName), 'Iİı', 'iii'))
                      like concat('%', :term, '%') escape '\\'
               or p.phone like concat('%', :term, '%') escape '\\'
            """)
    // One page plus the total (Spring Data derives the count query from the one above)
    Page<Patient> search(@Param("term") String term, Pageable pageable);
}
