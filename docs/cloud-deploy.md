# Cloud deploy: Vercel, Render, and Supabase

Workora Phase 0 is split across three services:

| Piece | Host | Why |
| --- | --- | --- |
| React frontend | Vercel | Static Vite build |
| Spring Boot API | Render | Vercel cannot run the Java process |
| PostgreSQL | Supabase | Managed Postgres for Flyway and JPA |

The browser should call `/api` on the Vercel domain. After the Render URL exists, add a Vercel rewrite from `/api/:path*` to `https://<render-service>/api/:path*` so refresh cookies stay first-party.

## 1. Supabase

1. Create a project on the free plan.
2. Copy the database host, user, and password from Project Settings → Database.
3. Use a JDBC URL with SSL:

```text
jdbc:postgresql://<host>:5432/postgres?sslmode=require
```

If the direct host is IPv6-only from the API host, use the Supabase pooler host instead and keep `sslmode=require`.

Do not put the password in git.

## 2. Render API

1. Create a Web Service from `agattus/workora`.
2. Use the repo `render.yaml`, or set runtime to Docker with context `backend` and Dockerfile `backend/Dockerfile`.
3. Set the secret environment variables from `render.yaml`.
4. Generate `WORKORA_JWT_SECRET` with at least 32 characters.
5. Set `WORKORA_PUBLIC_APP_URL` to the Vercel URL and `WORKORA_CORS_ORIGINS` to that same origin.
6. Confirm `GET /actuator/health` returns `UP`. Flyway runs on startup.
7. Render disks are ephemeral. Set `WORKORA_STORAGE_PROVIDER=s3` and the `WORKORA_S3_*` variables to a private S3-compatible bucket, such as Supabase Storage. Do not make the bucket public. Logo and document files are served only through authenticated API endpoints. Production document persistence is not verified until an upload, restart or redeploy, and download succeed against that bucket.
8. Set `WORKORA_MAIL_PROVIDER=smtp` plus `WORKORA_SMTP_HOST`, `WORKORA_SMTP_PORT`, `WORKORA_SMTP_FROM`, and credentials if the provider requires them. If SMTP is missing, invitations are created but the API reports that production email cannot be delivered. Do not enable invitation development links in production.

Leave `WORKORA_BOOTSTRAP_ENABLED=true` only until the first company is created, then set it to `false`.

## 3. Vercel frontend

1. Import `agattus/workora`.
2. Set Root Directory to `frontend`.
3. Framework preset: Vite. Build command `npm run build`. Output directory `dist`.
4. Keep `VITE_API_BASE_URL=/api/v1`.
5. After Render is live, add the `/api` rewrite to the Render service.

## First login

Open the Vercel URL `/setup` while bootstrap is enabled and no company exists. Create the owner account, then disable bootstrap on Render.
