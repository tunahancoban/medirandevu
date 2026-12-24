# MediRandevu

A hospital appointment system built as Spring Boot microservices with a Vue frontend.

Patients find a doctor, see the free time slots and book or cancel appointments. Doctors set
their weekly working hours and days off and see their own appointments. Admins manage
departments, doctors and patients and can search and cancel every appointment.

## Architecture

```
browser ── frontend (nginx) ── api-gateway ──┬── auth-service ─────────┐
                                             ├── doctor-service ───────┤── PostgreSQL
                                             ├── patient-service ──────┤   (one database
                                             └── appointment-service ──┘    per service)

auth-service ── Kafka ── doctor-service
```

| Service             | Port | Database       | Responsibility                                              |
|---------------------|------|----------------|-------------------------------------------------------------|
| api-gateway         | 8080 | -              | Single entry point; checks the JWT and routes `/api/*`      |
| auth-service        | 8081 | auth_db        | Accounts, login, JWT cookie, roles                          |
| patient-service     | 8082 | patient_db     | Patient profiles                                            |
| appointment-service | 8083 | appointment_db | Booking, cancelling, searching appointments                 |
| doctor-service      | 8084 | doctor_db      | Departments, doctor profiles, working hours, days off       |
| frontend            | 5173 | -              | Vue 3 single-page app (8000 when run in Docker)             |

`common` is a shared library module (error handling, security helpers, event classes) used by
the services.

### Creating a doctor

An admin creates a doctor in one request to auth-service. The account and an event are written
in the same database transaction (transactional outbox); a relay then publishes the event to
Kafka and doctor-service creates the profile from it. doctor-service replies through Kafka:

- profile created: the account becomes `ACTIVE` and the doctor can log in
- profile rejected (for example the department no longer exists): the account is deleted

Until the reply arrives the account is `PENDING_PROFILE` and cannot log in. Accounts that stay
pending are listed in the admin panel, where their profile data can be sent again.

## Tech stack

- Java 21, Spring Boot 4, Spring Security, Spring Data JPA, Flyway
- PostgreSQL 16, Apache Kafka 4 (KRaft, single node)
- Vue 3, Vue Router, Pinia, Vite, Vitest
- Docker, Docker Compose, nginx

## Requirements

- Docker with the Compose plugin
- For running the services outside Docker: JDK 21 and Node.js 22.18+ or 24.12+

## Setup

Copy the example environment file and fill in the values:

```bash
cp .env.example .env
```

`.env` holds the database credentials, the first admin account and the JWT signing key. It is
read by Docker Compose and by every service, and it is not committed. `.env.example` describes
each variable. A JWT key can be generated with:

```bash
openssl rand -base64 48
```

## Running

### Everything in Docker

```bash
docker compose --profile app up -d --build
```

The app is at http://localhost:8000. Only the frontend port is opened; the services talk to each
other inside the Compose network.

```bash
docker compose --profile app ps      # status
docker compose logs -f auth-service  # logs of one service
docker compose --profile app down    # stop (data is kept in volumes)
```

### Development

Start only PostgreSQL and Kafka in Docker:

```bash
docker compose up -d
```

Then run the services from the IDE, or all of them in the background with the script:

```bash
./scripts/start-all.sh               # services and frontend; logs in logs/
./scripts/stop-all.sh                # stop them
```

To run a single service or the frontend by hand:

```bash
./mvnw -pl common install -DskipTests          # once, and after every change in common
cd auth-service && ../mvnw spring-boot:run

cd frontend && npm install && npm run dev      # http://localhost:5173
```

Swagger UI for all services is available through the gateway at
http://localhost:8080/swagger-ui.html.

Do not run the services in the IDE and in Docker at the same time: both would join the same
Kafka consumer groups.

## Demo data

With the app running, the seed script adds departments, 40 doctors with working hours and 40
patients through the API:

```bash
python3 scripts/seed_demo_data.py                                   # development (gateway on 8080)
GATEWAY_URL=http://localhost:8000 python3 scripts/seed_demo_data.py # Docker
```

It logs in with `ADMIN_EMAIL` and `ADMIN_PASSWORD` from the environment. The demo accounts and
their passwords are listed at the top of the script. They are for local development only.

## Tests

```bash
./mvnw test                          # all backend modules
./mvnw -pl auth-service test         # one module

cd frontend
npm run test:unit -- --run          # unit tests (Vitest)
npm run lint                         # oxlint and ESLint (fixes what it can)
```

Some backend tests use the local PostgreSQL, so start it first with `docker compose up -d`.

## Project structure

```
api-gateway/           routing and JWT check
auth-service/          accounts, login, outbox relay
doctor-service/        departments, doctors, schedules
patient-service/       patient profiles
appointment-service/   appointments
common/                shared library
frontend/              Vue app, Dockerfile and nginx config
docker/postgres/       creates the four databases on first start
scripts/               start/stop helpers and demo data
docker-compose.yaml    PostgreSQL, Kafka and (profile "app") the application
.env.example           configuration variables
```
