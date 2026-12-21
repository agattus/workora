# Phase 0 status

Phase 0 foundation is implemented. Later phases are not started.

## What works

- Monorepo with Spring Boot API, React frontend, PostgreSQL, Flyway, and Docker Compose
- Original brand assets and guidelines
- Local bootstrap of the first company and owner when enabled and no tenant exists
- Login, logout, JWT access tokens, rotating HttpOnly refresh cookies
- Password hashing, role permissions, invitation accept/revoke/resend, password-reset tokens
- Existing-account invitation acceptance requires a matching session or password
- Tenant resolution from authenticated membership; tenant isolation tests
- Company profile, settings, and authorized logo upload
- Member list with search and pagination, role changes, activation/deactivation
- Audit log for security-relevant actions
- Responsive shell with honest later-phase unavailable pages and Coming Soon labels
- Overview metrics, profile gaps, onboarding checklist, and recent activity from live Phase 0 APIs
- People search with loading and empty states
- Confirmation dialogs for role changes, deactivating members, resending invitations, and revoking invitations

## Verification performed

- `cd backend && mvn test`
- `cd frontend && npm test && npm run build`
- Flyway `V1__phase0_foundation.sql` and `V2__manage_people_security.sql` applied on startup
- `docker compose up --build` with backend health `UP` and frontend HTTP 200
- API checks: bootstrap, login, refresh, company update, invitation, unauthenticated 401
- Browser flow: login, overview, company save, people, projects unavailable state, mobile overview, logout

## Remaining Phase 0 gaps

- Production invitation email requires SMTP environment variables. Local development writes messages to the mail outbox and reports that they were not emailed. Development links are returned only when explicitly enabled.
- Local development stores company logos on disk. Production should use private S3-compatible object storage because the Render filesystem is ephemeral.
- Testcontainers dependencies are present, but automated tests currently run against a local/Compose PostgreSQL `workora_test` database.
- Dark theme is token-ready only; Phase 0 ships the light theme.
- Global search covers people, which is the only searchable Phase 0 record type.
- No production administrator is seeded. Production bootstrap stays disabled unless an operator enables it.

## Not in Phase 0

Projects, workforce, sites, inventory, procurement, finance, billing, documents, reports, and Workora AI.
