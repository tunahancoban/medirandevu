package com.medirandevu.doctor_service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * Working hours of one weekday. {@code breakStart}/{@code breakEnd} are optional (lunch break):
 * send both or neither; the break must lie inside the working hours.
 */
public record ScheduleRequest(@NotNull DayOfWeek dayOfWeek,
                              @NotNull LocalTime startTime,
                              @NotNull LocalTime endTime,
                              @NotNull @Min(5) @Max(120) Integer slotMinutes,
                              LocalTime breakStart,
                              LocalTime breakEnd) { }
