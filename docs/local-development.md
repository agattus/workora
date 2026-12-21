# Local development

## Prerequisites

- Java 21
- Maven 3.9+
- Node.js 22
- PostgreSQL 16
- Docker and Docker Compose (optional but recommended)

## Environment

Copy `.env.example` to `.env` and set:

- `POSTGRES_PASSWORD`
- `WORKORA_JWT_SECRET` (at least 32 characters)
- database URL and credentials for non-Docker runs

Never commit `.env`.

## Bootstrap

1. Start PostgreSQL, the backend, and the frontend.
2. Open `http://localhost:5173/setup` if bootstrap is enabled and no company exists.
3. Create the first company and owner. This is a local development path, not a production administrator seed.
4. Sign in at `/login`.

Invitation and password-reset messages are written to `WORKORA_MAIL_OUTBOX_DIR`. In the `dev` profile, the API also returns a development link so the flow can be completed without SMTP.

## Useful commands

```bash
# Create the test database once
# CREATE DATABASE workora_test;

# Backend tests
cd backend && mvn test

# Frontend tests and production build
cd frontend && npm test && npm run build

# Health
curl http://localhost:8080/actuator/health
```

## Profiles

- `dev` — bootstrap and development links enabled by default
- `prod` — bootstrap disabled, Swagger disabled, secure cookies
- `test` — used by automated tests against `workora_test`
