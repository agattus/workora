# Workora

Run your business. Not behind it.

Workora is a multi-tenant business operations platform. This repository currently contains **Phase 0 — Foundation**: authentication, tenant isolation, company and user management, and the application shell.

## Stack

- Backend: Java 21, Spring Boot 3.5, Maven, Spring Security, JPA, Flyway, PostgreSQL
- Frontend: React, TypeScript, Vite, Tailwind CSS, React Router, TanStack Query
- Runtime: Docker Compose

## Local development

See [docs/local-development.md](docs/local-development.md).

```bash
cp .env.example .env
# edit secrets in .env
docker compose up --build
```

Without Docker:

```bash
# PostgreSQL must be running and match .env
cd backend && mvn spring-boot:run
cd frontend && npm install && npm run dev
```

The first company is created at `/setup` when `WORKORA_BOOTSTRAP_ENABLED=true` and no tenant exists. There is no hardcoded administrator account.

## Documentation

- [Brand guidelines](docs/brand-guidelines.md)
- [Local development](docs/local-development.md)
- [Deployment](docs/deployment.md)
- [Cloud deploy](docs/cloud-deploy.md)
- [Phase 0 status](docs/phase-0-status.md)
