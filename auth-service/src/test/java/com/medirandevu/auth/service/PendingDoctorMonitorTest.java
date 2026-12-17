package com.medirandevu.auth.service;

import com.medirandevu.auth.dto.PendingDoctorResponse;
import com.medirandevu.auth.repository.UserRepository;
import com.medirandevu.auth.service.classes.PendingDoctorMonitor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class PendingDoctorMonitorTest {

    @Mock UserRepository userRepository;
    @InjectMocks PendingDoctorMonitor monitor;

    @Test
    void warnsOnlyAboutAccountsWaitingFiveMinutesOrMore(CapturedOutput output) {
        when(userRepository.findPendingDoctors()).thenReturn(List.of(
                new PendingDoctorResponse(7L, "new@example.com", 3),        // just created, fine
                new PendingDoctorResponse(8L, "stuck@example.com", 300),
                new PendingDoctorResponse(9L, "older@example.com", 7200)));

        monitor.warnAboutStuckAccounts();

        assertThat(output).contains("WARN").contains("2 doctor account(s)").contains("[8, 9]")
                // ids only: emails stay out of the log
                .doesNotContain("stuck@example.com");
    }

    @Test
    void staysQuietWhenNothingIsStuck(CapturedOutput output) {
        when(userRepository.findPendingDoctors()).thenReturn(List.of(
                new PendingDoctorResponse(7L, "new@example.com", 3)));

        monitor.warnAboutStuckAccounts();

        assertThat(output).doesNotContain("waiting for a profile");
    }
}
