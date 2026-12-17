package com.medirandevu.auth.repository;

import com.medirandevu.common.security.Role;
import com.medirandevu.auth.entity.User;
import com.medirandevu.auth.dto.PendingDoctorResponse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
    boolean existsByRole(Role role);

    /**
     * Doctor accounts still waiting for their profile, oldest first. The waiting time is
     * computed by the database, so the JVM's time zone cannot skew it.
     */
    @Query(value = """
            SELECT id, email, CAST(EXTRACT(EPOCH FROM (NOW() - created_at)) AS BIGINT) AS waiting_seconds
            FROM users
            WHERE status = 'PENDING_PROFILE'
            ORDER BY created_at
            """, nativeQuery = true)
    List<PendingDoctorResponse> findPendingDoctors();
}
