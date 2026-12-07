# Quaydesk

A small service desk back-office. A support team uses it to triage incoming tickets, keep an eye on
response deadlines, see who is overloaded, and bring old tickets over from a spreadsheet.

It is a portfolio project: a complete, runnable example of a Spring Boot + Angular business application,
with authentication, role-based rules, server-side tables, a CSV import, scheduled jobs and tests against a
real database. All companies, people and tickets in it are invented.

**Live demo: https://quaydesk.onrender.com** (sign in with one of the demo buttons). It runs on a free
instance that sleeps when nobody uses it, so the first visit after a quiet spell takes about two minutes.

![Overview](docs/screenshots/01-overview.png)

## Run it

You need Docker.

```bash
docker compose up --build
```

The first build takes a few minutes. Then open **http://localhost:8080** and sign in with one of the demo
accounts (password `demo1234`):

| Account                | Role         | Can do                                                        |
|------------------------|--------------|---------------------------------------------------------------|
| `nadia@quaydesk.test`  | Support lead | Everything, including import, background jobs and team admin  |
| `tomasz@quaydesk.test` | Agent        | Pick up tickets, change their own tickets, comment on any     |

The API documentation (Swagger UI) is at **http://localhost:8080/api/swagger-ui.html**.

On first start the API fills an empty database with about four months of history, relative to the current
date, so the dashboard always looks current. `docker compose down -v` resets it.

## What is in it

**Overview.** The queue at a glance (open, unassigned, close to deadline, past deadline, assigned to you),
each number linking to the matching ticket list. A 30-day chart of created and resolved tickets, the share
resolved within target compared with the previous 30 days, the tickets due next, and open tickets per person.

**Tickets.** A server-side table: paging, sorting and filters run in PostgreSQL, not in the browser. Saved
views (open, unassigned, close to deadline, past deadline, mine), search by subject, customer or ticket
number, filters for priority, category, customer, assignee and date range. The whole state lives in the URL,
so any view can be bookmarked or shared. The current list can be downloaded as CSV.

**Ticket page.** Full timeline (notes, status changes, assignments, missed deadlines), internal notes,
status and priority changes, pick up / release / reassign. Allowed status changes are enforced by the
server; the API also returns what the signed-in user may do with the ticket, so the UI never has to guess.

**Deadlines.** Each priority has a resolution target (urgent 4 h, high 24 h, medium 72 h, low 120 h). A
ticket is "close to deadline" in the last fifth of its target. One implementation of that rule is used by
the ticket list, the filters and the dashboard, and a test checks that the dashboard numbers match the lists
they link to.

**CSV import (leads).** Upload, then review a row-by-row report before anything is saved: unknown customers,
typos in priority or category, future dates, deactivated assignees, duplicate rows. Valid rows can be
imported while the rest are skipped. `docs/sample-import.csv` has a mix of good and bad rows to try.

**Background jobs (leads).**

| Job          | Schedule        | What it does                                                                 |
|--------------|-----------------|------------------------------------------------------------------------------|
| SLA monitor  | every 5 minutes | Flags open tickets that went past their deadline and notes it on the ticket  |
| Daily stats  | 00:10 UTC       | Stores one row of stats per finished day; catches up on missed days          |
| Auto-close   | 01:30 UTC       | Closes tickets that stayed resolved for 7 days, in chunks of 200             |

Every run, scheduled or started with "Run now", takes a [ShedLock](https://github.com/lukas-krecan/ShedLock)
lock in PostgreSQL first, so scaling the API to several instances never runs a job twice. Runs are recorded
and shown on the Jobs page.

**Team (leads).** Add people, change roles, deactivate. Deactivating someone puts their open tickets back in
the queue.

## How it is built

**Backend** (`backend/`): Java 21, Spring Boot 3.5, Spring Security as an OAuth2 resource server with
HS256-signed JWTs, Spring Data JPA with Specifications for the filters, plain SQL for the dashboard
aggregates, Flyway migrations, PostgreSQL 17, ShedLock, Apache Commons CSV and springdoc-openapi. Errors are
returned as RFC 9457 problem documents.

**Frontend** (`frontend/`): Angular 21 with standalone components, signals and zoneless change detection,
PrimeNG 21, Chart.js. A typed API client, a functional HTTP interceptor and route guards for the two roles.

**Runtime**: three containers. nginx serves the Angular build and proxies `/api` to the API, so the browser
only ever talks to one origin and no CORS setup is needed.

```
backend/src/main/java/app/quaydesk/
  auth/        login and JWT issuing
  ticket/      ticket model, status rules, SLA state, search filters, service, REST controller
  importer/    CSV check and import
  dashboard/   aggregates and the daily stats table
  jobs/        job runner (ShedLock + run history), the three jobs, scheduling
  user/  customer/  common/  config/  demo/ (demo data generator)
frontend/src/app/
  core/        API client, auth, interceptor, guards, models
  shared/      SLA gauge, priority mark, status pill, avatar
  pages/       overview, tickets, ticket detail, import, jobs, team, login
```

A few decisions worth knowing about:

- The ownership rules (leads can change anything, agents only their own tickets) live in the backend
  service. Each ticket response includes a `permissions` block that the UI reads.
- Status transitions are a small state machine in `TicketStatus`; invalid moves answer `409`.
- Demo data is generated with a fixed random seed, so every fresh start tells the same story. Overdue open
  tickets are left unflagged on purpose, so the SLA monitor has real work on its first run.
- PrimeNG 22 moved to a license-key model, so the frontend uses Angular 21 and PrimeNG 21, the latest MIT
  release.

## Tests

```bash
cd backend
./mvnw verify
```

27 tests. Unit tests cover the ticket rules (status transitions, deadlines, the "close to deadline" window,
ticket numbers) and reading a `DATABASE_URL`. Integration tests run the whole API against a real PostgreSQL
started by [Testcontainers](https://testcontainers.com/): what each role may and may not do, server-side
filtering and sorting, the CSV report, the SLA monitor, the dashboard numbers matching their lists, and the
public-demo safeguards. Docker must be running.

## Deploying a public demo

The root `Dockerfile` builds one container: the Angular app is bundled into the Spring Boot jar, so a
single web service is enough. `render.yaml` describes it for [Render](https://render.com) (free web
service); the database can be any PostgreSQL, for example a free [Neon](https://neon.tech) project.

1. Create the PostgreSQL database and copy its connection string (`postgresql://user:password@host/db?sslmode=require`).
2. In Render choose *New > Blueprint*, pick this repository, and paste the connection string as `DATABASE_URL`.
   Render generates `JWT_SECRET` itself.

The image runs with the `prod` profile, which has no fallback values: without a database and a JWT secret
from the host it does not start. It also turns on public-demo mode:

- the demo data is regenerated at start-up once it is more than 12 hours old, and every night at 03:00 UTC
  (the *Demo reset* job), so dates stay current and whatever visitors change is undone;
- the two demo sign-ins cannot be deactivated or have their role changed, so nobody can lock others out;
- the sign-in page says that it is a shared demo.

On Render's free plan the service sleeps after 15 minutes without traffic, and the first request after that
waits for it to start again. The image is tuned for that small instance: a class-data-sharing archive built
during the image build, serial GC and C1-only compilation.

## Local development

```bash
docker compose up -d db api      # database on localhost:5433, API on localhost:8081
cd frontend && npm install && npm start
```

`npm start` serves the app on http://localhost:4200 and proxies `/api` to the API on port 8081. Use
Node 22 or 24. To run the API from an IDE instead, start only `db` and set
`DB_URL=jdbc:postgresql://localhost:5433/quaydesk`.

## Configuration

| Variable        | Default                     | Used for                                                       |
|-----------------|-----------------------------|----------------------------------------------------------------|
| `WEB_PORT`      | `8080`                      | Port of the web app                                            |
| `DB_PASSWORD`   | `quaydesk`                  | PostgreSQL password                                            |
| `JWT_SECRET`    | a demo value                | Signing key for tokens, at least 32 characters                 |
| `DEMO_SEED`     | `true`                      | Fill an empty database with demo data                          |
| `FIRST_LEAD_EMAIL`, `FIRST_LEAD_PASSWORD` | empty | With demo data off: the first support lead's sign-in     |
| `JOBS_ENABLED`  | `true`                      | Turn the scheduled jobs off                                    |
| `CORS_ORIGINS`  | empty                       | Only if the web app is served from a different domain          |

Copy `.env.example` to `.env` to change them. Change `JWT_SECRET` before putting this anywhere public.

## Screenshots

| | |
|---|---|
| ![Ticket list](docs/screenshots/02-tickets.png) | ![Ticket page](docs/screenshots/03-ticket.png) |
| ![CSV import check](docs/screenshots/04-import-check.png) | ![Background jobs](docs/screenshots/05-jobs.png) |
| ![API documentation](docs/screenshots/06-api-docs.png) | |
