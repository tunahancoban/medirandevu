package com.medirandevu.appointment.config;

import com.medirandevu.appointment.dto.CreateAppointmentRequest;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Clock;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @Future must compare with Istanbul time (the Clock bean), not the JVM's zone.
 * Most telling when run with another zone, e.g. -DargLine=-Duser.timezone=Pacific/Kiritimati (UTC+14).
 */
@SpringBootTest
class TimeConfigTest {

    @Autowired Validator validator;
    @Autowired Clock clock;

    @Test
    void futureUsesIstanbulClock() {
        LocalDateTime istanbulNow = LocalDateTime.now(clock);

        assertThat(validator.validate(new CreateAppointmentRequest(1L, istanbulNow.plusHours(1)))).isEmpty();
        assertThat(validator.validate(new CreateAppointmentRequest(1L, istanbulNow.minusMinutes(1)))).isNotEmpty();
    }
}
