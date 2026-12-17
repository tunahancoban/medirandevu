-- Which user an outbox event is about, so the admin panel can send a doctor's
-- DoctorAccountCreated message again ("Tekrar dene" for an account stuck in PENDING_PROFILE).
ALTER TABLE outbox_events ADD COLUMN aggregate_id BIGINT;

-- Existing events carry the user id only inside the JSON payload
UPDATE outbox_events
SET aggregate_id = (payload::json ->> 'userId')::BIGINT
WHERE event_type = 'DOCTOR_ACCOUNT_CREATED';

CREATE INDEX idx_outbox_events_aggregate ON outbox_events (aggregate_id);
