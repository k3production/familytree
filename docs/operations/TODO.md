# TODO — Pre-Deployment Checklist

## High-Priority Infrastructure Gaps (Fix Before Deploying)

- [ ] **Remove hardcoded dev secret fallbacks and require production env vars**
  - Wire `JWT_SECRET`, `BOOTSTRAP_ADMIN_USERNAME`, and `BOOTSTRAP_ADMIN_PASSWORD` into `compose.yaml` using required variable syntax (e.g., `${JWT_SECRET:?required}`, `${BOOTSTRAP_ADMIN_PASSWORD:?required}`) so containers fail fast instead of falling back to defaults.
  - Remove default fallbacks for `JWT_SECRET` and `BOOTSTRAP_ADMIN_PASSWORD` in `src/main/resources/application-postgres.yml` (or a dedicated `prod` profile) so known repo secrets (`familytree-local-dev-jwt-secret-...`, `admin123`, `POSTGRES_PASSWORD=familytree`) can never be used outside local dev.

- [ ] **Restrict exposed network ports and enforce TLS**
  - Remove public port mapping for PostgreSQL in `compose.yaml` (or bind to `127.0.0.1:${POSTGRES_PORT:-5432}:5432`) so port `5432` is never exposed on `0.0.0.0`.
  - Bind the Spring Boot app port to `127.0.0.1:${APP_PORT:-8080}:8080` and serve traffic behind a TLS-terminating reverse proxy (e.g., Caddy or Nginx) or a private mesh/tunnel (e.g., Tailscale or Cloudflare Tunnel).

- [ ] **Enable encryption at rest and automated encrypted backups**
  - Enable full-disk/volume encryption on the host storing `familytree_pgdata` and `familytree_photos`.
  - Configure scheduled, encrypted off-site backups (e.g., `restic` or `age`) covering `pg_dump` database snapshots and `/data/photos`.

- [ ] **Add per-IP rate limiting on `POST /auth/login` (edge / reverse proxy and optional app-level)**
  - Enforce per-IP request rate limiting (e.g., Nginx `limit_req_zone`/`limit_req`, Caddy rate-limit module, or Cloudflare WAF rule) on `POST /auth/login` returning `429 Too Many Requests` to protect against brute-force and BCrypt DoS before traffic reaches the JVM.
  - Optionally add an application-level per-IP sliding-window rate limiter on `POST /auth/login` (deferred for current scale; per-account DB lockout is already implemented).
  - If the application later needs the real client IP behind the proxy (e.g., for audit logs or app-level rate limiting), configure `server.forward-headers-strategy=native` (or `framework`) rather than reading `X-Forwarded-For` directly.

- [ ] **Force password change on first login for the bootstrap `ADMIN` account**
  - Currently `AdminBootstrapRunner` seeds the initial global `ADMIN` with `mustChangePassword = false` so local/automated startup works out of the box; consider setting `mustChangePassword = true` (or making it configurable via env var) for production deployments.

## Planned Feature Enhancements

- [ ] **Export family tree to GEDCOM (`GET /exports/gedcom`)**
  - Implement GEDCOM 5.5.1 (UTF-8) export in pure Java (zero new dependencies), synthesizing `FAM` records from `parent_child_relationship` and `partnership_relationship`, mapping `yyyy~` approximate years to `ABT <year>`, restricting to `ADMIN` / `FAMILY_ADMIN` with `AUDIT.PII` logging, and supporting an optional `maskLiving=true` privacy mode.
  - Phase 2 (optional): GEDZIP (`.gdz`) archive bundling stripped photos from `PhotoStorage`.
  - See full feasibility analysis: [GEDCOM Export Feasibility](../analysis/GEDCOM_EXPORT_FEASIBILITY.md).
