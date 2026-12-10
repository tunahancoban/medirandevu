-- Who cancelled the appointment, so a patient can see that the doctor (or the hospital) cancelled it.
-- Rows cancelled before this column existed keep NULL.
ALTER TABLE appointments
    ADD COLUMN cancelled_by VARCHAR(10),
    ADD CONSTRAINT chk_appointment_cancelled_by CHECK (
        cancelled_by IS NULL
        OR (status = 'CANCELLED' AND cancelled_by IN ('PATIENT', 'DOCTOR', 'ADMIN')));
