-- auth-service user id of the doctor (doctors.user_id in doctor_db), copied from doctor-service's
-- slot validation at booking time. Lets a logged-in doctor (X-User-Id) list their appointments
-- without asking doctor-service which doctor profile belongs to them.
-- NOT NULL without a default assumes the table is empty (true when this was added).
ALTER TABLE appointments ADD COLUMN doctor_user_id BIGINT NOT NULL;

CREATE INDEX idx_appointments_doctor_user_start ON appointments (doctor_user_id, start_time);
