-- Days a doctor closes for booking (leave, congress...). ScheduleServiceImpl offers no slots on them.
-- One row per day, so a single day of a longer leave can be opened again on its own.
CREATE TABLE doctor_time_off (
    id        BIGSERIAL    PRIMARY KEY,
    doctor_id BIGINT       NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    off_date  DATE         NOT NULL,
    reason    VARCHAR(200),
    -- Also the index for the "is the doctor off on this day?" lookup done for every slot query
    CONSTRAINT uq_time_off_doctor_date UNIQUE (doctor_id, off_date)
);
