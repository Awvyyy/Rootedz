# Rootedz

[![CI](https://github.com/Awvyyy/Rootedz/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Awvyyy/Rootedz/actions/workflows/ci.yml) · [MIT License](LICENSE)

A discussion forum built with Spring Boot, React, PostgreSQL and RabbitMQ.
Each **Root** is a community, each **Branch** is a post, and each **Leaf** is a comment.

[Local setup](#local-setup) · [API](#api) · [Event delivery](#event-delivery) · [Tests](#tests) · [Deployment](#deployment)

![Rootedz showing the community feed, filters and a photography post](docs/images/feed.png)

<details>
<summary>Open the discussion and see how helpful votes appear</summary>

![A photography discussion with three replies and helpful vote counts](docs/images/discussion.png)

</details>

Both screenshots show the React app running locally with sample posts and replies.

## How it works

Readers can browse communities, posts and comments without signing in. Verified members can start a community, write posts, like a post and mark comments as helpful. Profiles show contributions and reactions.

For example, a **Photography** community might have a post called **Where can I shoot at night in Tallinn?**. Each location suggestion is a comment. When someone marks a suggestion as helpful, the API immediately updates the score. A background worker then checks it against the votes stored in PostgreSQL.

| Layer | Implementation |
| --- | --- |
| [Web app](frontend/src) | React 19, React Router, TanStack Query, Vite and Vitest |
| [REST API](src/main/java/com/example/demo) | Java 17, Spring Boot 4, Spring Security, JWT and Spring Data JPA |
| [Storage](src/main/resources/schema.sql) | PostgreSQL with case-insensitive identity indexes, per-user votes and an event outbox |
| [Background work](src/main/java/com/example/demo/messaging) | RabbitMQ consumers for email and comment scores |
| [Operations](deploy) | Docker Compose, Nginx, Cloudflare Tunnel, Prometheus and Grafana |

## Local setup

Use JDK 17, Node.js 24 with npm, Docker Compose and PostgreSQL with the `psql` client.
The commands below use PowerShell from the repository root. The [local Compose file](docker-compose.yml) starts RabbitMQ only.

### 1. Configure the application

```powershell
Copy-Item .env.example .env
```

Edit the new `.env` file before starting either service. Spring Boot and Compose both read it.

- Set `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME` and `DB_PASSWORD` for your local database. The example uses `localhost:5432` and `rootedz` for both the database and role.
- Set `JWT_SECRET` to a Base64-encoded random key of at least 32 bytes. You can generate one with `openssl rand -base64 32`.
- Choose a local `RABBITMQ_USERNAME` and `RABBITMQ_PASSWORD` before the broker initializes its data volume.
- Configure `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME` and `MAIL_PASSWORD` to receive verification emails through an SMTP server with STARTTLS. Use a test mailbox for development.

Keep credentials in your local environment. The tracked [template](.env.example) contains the available settings.

### 2. Initialize PostgreSQL

Start with an empty database owned by the application role. If neither exists, run the first two commands as a PostgreSQL administrator. Adjust the names if you changed the defaults.

```powershell
createuser -h localhost -U postgres --pwprompt rootedz
createdb -h localhost -U postgres --owner=rootedz rootedz
```

Apply the current schema once. Hibernate validates the tables at startup.

```powershell
psql -h localhost -U rootedz -d rootedz -v ON_ERROR_STOP=1 -1 -f src/main/resources/schema.sql
```

For an existing installation, back up the database and review the numbered [upgrade scripts](deploy/postgres). Apply only the missing changes in order. The scripts cover case-insensitive identities, social counters and likes, outbox retries and retention, and the branch photo flag.

### 3. Start RabbitMQ and the API

```powershell
docker compose up -d --wait rabbitmq
.\gradlew.bat bootRun
```

On macOS or Linux, use `sh gradlew bootRun`. Check [Spring Boot health](http://localhost:8080/actuator/health) once the API starts.

### 4. Start the frontend

Open a second terminal at the repository root.

```powershell
Set-Location frontend
npm ci
npm run dev
```

Open [localhost:5173](http://localhost:5173). To check the request path, compare [the community feed through Vite](http://localhost:5173/api/root) with [the same feed on Spring Boot](http://localhost:8080/root). An empty database has no communities yet.

## API

The [web client](frontend/src/api/client.js) uses `/api` by default. [Vite](frontend/vite.config.js) and [Nginx](frontend/nginx.conf) strip that prefix before forwarding requests to Spring Boot. The paths below are relative to `http://localhost:8080`.

| Action | Request |
| --- | --- |
| Register | `POST /auth/register` with `username`, `email` and `password` |
| Sign in | `POST /auth/login` with `username` and `password` |
| Verify an email | `GET /auth/verify?token=…` |
| Read a profile | `GET /user/{username}` or `GET /user/me` for the signed-in user |
| Browse communities and posts | `GET /root`, `GET /root/{title}`, `GET /branch?rootTitle=Photography&page=0&size=25` |
| Read a post and its comments | `GET /branch/{branchId}`, `GET /leaves/branch/{branchId}` |
| Publish content | `POST /root/create`, `POST /branch/create`, `POST /leaves/create` |
| Like or unlike a post | `POST` or `DELETE` on `/branch/{branchId}/like` |
| Mark a comment as helpful or undo it | `POST /leaves/like/{leafId}` or `DELETE /leaves/unlike/{leafId}` |

Usernames and email addresses are matched case-insensitively. The web app keeps the access token in [session storage](frontend/src/auth/session.js) and sends it as `Authorization: Bearer <token>` for authenticated requests.

The main web routes are `/`, `/r/:rootTitle`, `/b/:branchId` and `/u/:username`. See [App.jsx](frontend/src/App.jsx) for account, verification and publishing routes.

## Event delivery

A request can commit while RabbitMQ is temporarily unavailable. The [transactional outbox](src/main/java/com/example/demo/outbox) keeps the work in PostgreSQL between attempts. Events that exhaust the retry limit are marked as failed.

1. [LeafService](src/main/java/com/example/demo/leaf/LeafService.java) saves the vote, updates the counters and writes an outbox event in one transaction. [VerificationService](src/main/java/com/example/demo/emailVerification/VerificationService.java) uses the same pattern for email.
2. [OutboxPublisher](src/main/java/com/example/demo/outbox/OutboxPublisher.java) claims pending events in batches and waits for broker confirmation. Returned, rejected or timed-out messages follow the retry policy.
3. Consumers handle redelivery differently. The [email listener](src/main/java/com/example/demo/messaging/EmailMessageListener.java) checks the event ID against processing records. The [score service](src/main/java/com/example/demo/messaging/LeafStatsService.java) locks the comment and counts the stored votes again, so replaying a message cannot add an extra vote.

Publisher retries use `OUTBOX_RETRY_*`. Consumer retries use `CONSUMER_RETRY_*`. See [application.properties](src/main/resources/application.properties) for timeouts and retention, and [RabbitConfig](src/main/java/com/example/demo/config/RabbitConfig.java) for queue and dead-letter routing.

## Tests

[GitHub Actions](.github/workflows/ci.yml) runs the Java 17 backend tests and the Node.js 24 frontend checks in parallel on pushes to `main` and pull requests targeting `main`.

Start Docker for [RabbitDeliveryTest](src/test/java/com/example/demo/messaging/RabbitDeliveryTest.java). Testcontainers starts a fresh RabbitMQ broker and exercises both vote routes, recovery after a transient failure and dead-letter delivery after three failed attempts. The test uses the application listener and replaces only the score service at the database boundary.

Run the backend tests from the repository root and the frontend checks from `frontend` after installing its dependencies.

```powershell
.\gradlew.bat test
Set-Location frontend
npm run test:run
npm run lint
npm run build
```

Start with [publisher confirmation tests](src/test/java/com/example/demo/outbox/OutboxPublisherTest.java), [duplicate delivery tests](src/test/java/com/example/demo/messaging/idempotency/IdempotencyServiceTest.java) and [frontend pagination tests](frontend/src/pages/Pagination.test.jsx). Use `npm test` for interactive Vitest runs.

## Deployment

The [production stack](compose.production.yml) runs Nginx, the API and RabbitMQ. It expects external PostgreSQL and SMTP services. Separate Compose files add [Cloudflare Tunnel](compose.cloudflare.yml) and [monitoring](compose.monitoring.yml).

1. Copy [deploy/production.env.example](deploy/production.env.example) to `deploy/production.env`. Fill in credentials, the tunnel token and `DB_CA_CERT_FILE`. The backend mounts the PostgreSQL CA at `/run/secrets/postgres-ca.pem` for `sslmode=verify-full`.
2. Initialize or upgrade the database as described above. Review [backup and restore tools](deploy/postgres) before migrating existing data.
3. Route the tunnel to `http://frontend:80`. The [preflight script](deploy/preflight.ps1) checks the `https://rootedz.eu` origin and `CF-IPCountry` header. Adapt those checks and the environment together for another domain.
4. Run the preflight checks and start all three Compose files with the same environment.

```powershell
.\deploy\preflight.ps1 -EnvFile deploy/production.env
docker compose --env-file deploy/production.env -f compose.production.yml -f compose.cloudflare.yml -f compose.monitoring.yml up -d --build
```

### Operational checks

- Confirm that Nginx responds at `/healthz` and the backend responds at `/api/actuator/health` through the proxy.
- Test registration, email verification, publishing a post and marking a comment as helpful. The [DNS helpers](deploy/dns) cover the project’s mail domain.
- Country detection defaults to `ZZ`. Only enable `TRUST_COUNTRY_HEADERS` behind a proxy that controls the selected header. The [resolver](src/main/java/com/example/demo/auth/CountryCodeResolver.java) accepts `CF-IPCountry`, `CloudFront-Viewer-Country` or `X-Vercel-IP-Country`.
- Prometheus and Grafana bind to loopback ports `9090` and `3000` by default. The [monitoring configuration](deploy/monitoring) includes alerts and a dashboard. Keep the broker and management endpoints private.

## License

Rootedz is available under the [MIT License](LICENSE). Third-party libraries, fonts and tools retain their own licenses.
