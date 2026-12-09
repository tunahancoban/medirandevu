CREATE TABLE patients (
    id          BIGSERIAL   PRIMARY KEY,
    -- auth-service user id (X-User-Id from the gateway); one profile per account
    user_id     BIGINT      NOT NULL UNIQUE,
    first_name  VARCHAR(50) NOT NULL,
    last_name   VARCHAR(50) NOT NULL,
    birth_date  DATE        NOT NULL,
    gender      VARCHAR(10) NOT NULL,
    phone       VARCHAR(20) NOT NULL,
    blood_type  VARCHAR(10),
    created_at  TIMESTAMP   NOT NULL,
    updated_at  TIMESTAMP   NOT NULL
);
