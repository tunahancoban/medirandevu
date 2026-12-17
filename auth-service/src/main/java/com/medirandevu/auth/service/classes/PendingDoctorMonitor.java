package com.medirandevu.auth.service.classes;

import com.medirandevu.auth.dto.PendingDoctorResponse;
import com.medirandevu.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * A profile normally arrives within a second. An account still pending after a few minutes means
 * doctor-service is down or a message went to a DLT; nobody would notice otherwise, so log it.
 * The admin panel lists these accounts and can send their profile data again.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PendingDoctorMonitor {

    static final long STUCK_AFTER_SECONDS = 5 * 60;

    private final UserRepository userRepository;

    @Scheduled(initialDelay = 60_000, fixedDelay = 5 * 60_000)
    public void warnAboutStuckAccounts() {
        List<Long> stuck = userRepository.findPendingDoctors().stream()
                .filter(p -> p.waitingSeconds() >= STUCK_AFTER_SECONDS)
                .map(PendingDoctorResponse::id)
                .toList();
        if (!stuck.isEmpty()) {
            log.warn("{} doctor account(s) waiting for a profile for over {} min: {}. "
                    + "Check doctor-service and the *.DLT topics.", stuck.size(), STUCK_AFTER_SECONDS / 60, stuck);
        }
    }
}
