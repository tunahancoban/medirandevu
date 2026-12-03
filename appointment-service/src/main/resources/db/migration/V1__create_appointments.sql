-- Needed for EXCLUDE constraints that mix "=" on BIGINT with "&&" on time ranges
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- patient_id and doctor_id point into other services' databases (auth_db, doctor_db),
-- so there are no foreign keys: existence is checked through doctor-service at booking time.
CREATE TABLE appointments (
    id           BIGSERIAL   PRIMARY KEY,
    patient_id   BIGINT      NOT NULL,   -- auth-service user id (X-User-Id)
    doctor_id    BIGINT      NOT NULL,   -- doctor-service doctors.id
    start_time   TIMESTAMP   NOT NULL,   -- local time, Europe/Istanbul (same as doctor-service)
    end_time     TIMESTAMP   NOT NULL,
    status       VARCHAR(20) NOT NULL,
    created_at   TIMESTAMP   NOT NULL,
    cancelled_at TIMESTAMP,

    CONSTRAINT chk_appointment_time   CHECK (end_time > start_time),
    CONSTRAINT chk_appointment_status CHECK (status IN ('BOOKED', 'CANCELLED')),
    -- cancelled_at is filled exactly when the appointment is cancelled
    CONSTRAINT chk_appointment_cancelled CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)),

    -- A doctor cannot have two active appointments whose times overlap.
    -- Stronger than UNIQUE(doctor_id, start_time): also catches 09:00-09:30 vs 09:20-09:40
    -- after the doctor changes slot length. Cancelled rows are ignored, so a freed slot can be rebooked.
    CONSTRAINT ex_doctor_no_overlap EXCLUDE USING gist (
        doctor_id WITH =,
        tsrange(start_time, end_time) WITH &&
    ) WHERE (status = 'BOOKED'),

    -- Same for the patient: no two overlapping active appointments, even with different doctors
    CONSTRAINT ex_patient_no_overlap EXCLUDE USING gist (
        patient_id WITH =,
        tsrange(start_time, end_time) WITH &&
    ) WHERE (status = 'BOOKED')
);

-- "My appointments" (patient) and a doctor's day/availability lookups
CREATE INDEX idx_appointments_patient_start ON appointments (patient_id, start_time);
CREATE INDEX idx_appointments_doctor_start  ON appointments (doctor_id, start_time);
