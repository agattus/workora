# Deployment

## Compose

`docker-compose.yml` starts PostgreSQL, the Spring Boot API, and an nginx frontend that proxies `/api` to the backend.

Required environment variables:

- `POSTGRES_PASSWORD`
- `WORKORA_JWT_SECRET`

Production profile template:

- `SPRING_PROFILES_ACTIVE=prod`
- `WORKORA_BOOTSTRAP_ENABLED=false`
- `WORKORA_INVITATION_EXPOSE_LINK=false`
- `WORKORA_COOKIE_SECURE=true`
- `WORKORA_CORS_ORIGINS` set to the real frontend origin
- `WORKORA_PUBLIC_APP_URL` set to the public app URL

## Health

- Backend: `GET /actuator/health`
- Frontend: nginx serves the built SPA

## Storage and mail

Phase 0 stores company logos on a local volume and writes outbound mail to an outbox directory. Replace these with S3-compatible storage and SMTP before production document workflows.

## Backups

Back up the PostgreSQL volume and the logo storage volume. Do not store JWT secrets or database passwords in source control.

## Database migrations

Flyway runs on backend startup. Never edit an applied migration; add a new versioned file instead.

## Vercel, Render, and Supabase

See [cloud-deploy.md](cloud-deploy.md). The frontend can run on Vercel, PostgreSQL on Supabase, and the Spring Boot API on Render.
