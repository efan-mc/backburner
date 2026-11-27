# Backburner

[![CI](https://github.com/efan-mc/backburner/actions/workflows/ci.yml/badge.svg)](https://github.com/efan-mc/backburner/actions/workflows/ci.yml)

Get your Letterboxd watchlist off the back burner. Upload your Letterboxd export and Backburner ranks your watchlist by how much you'll enjoy each film, one pick at a time, with the reason for each.

**Live:** https://backburner-production-9498df57.up.railway.app

No account needed. Try the sample watchlist if you don't have an export to hand.

## How it works

1. Upload the zip from Letterboxd (Settings → Data → Export your data).
2. Each film is matched to TMDB for its genres, keywords and director.
3. A taste model learns where your ratings differ from the audience's, and ranks your watchlist with that.
4. Picks come up one at a time: Watch, Seen it, or Not tonight.

## Stack

| Part | Tech |
|---|---|
| Backend | Java 21, Spring Boot 4.2, JdbcClient, Flyway |
| Database | PostgreSQL 18 (also the job queue, via `SKIP LOCKED`) |
| Frontend | React 19, TypeScript, Vite, Tailwind, TanStack Query |
| Data | TMDB API |
| Tests | JUnit 5, Testcontainers, Vitest, Playwright |
| Build & deploy | Gradle (Kotlin DSL), Docker, GitHub Actions, Railway |

Modules: `core` (model, matching, TMDB client, evaluation; no Spring), `app` (Spring Boot), `web` (React, built into the jar).

## API

All under `/api/members`. The member id is the shareable link to a list. Changing a list needs the edit token returned on upload, sent as `Authorization: Bearer <token>`.

| Method | Path | Does |
|---|---|---|
| `POST` | `/api/members/sample` | Load the sample watchlist |
| `POST` | `/api/members` | Upload an export (multipart `export`), returns `memberId` + `editToken` |
| `PUT` | `/api/members/{member}/export` | Replace a list with a newer export (edit token) |
| `GET` | `/api/members/{member}/jobs` | Matching progress |
| `GET` | `/api/members/{member}/picks` | Up to 8 picks. `?mode=tonight\|backlog`, `?exclude=1,2`, `?film=<id>` |
| `GET` | `/api/members/{member}/profile` | Counts, taste vs the audience, unmatched films |
| `POST` | `/api/members/{member}/films/{tmdbId}/seen` | Mark a film as seen (edit token) |
| `GET` | `/actuator/health` | Health check |

Uploads are rate limited per IP and globally. Errors are JSON problem details.

## Run it locally

Needs JDK 21, Docker and a [TMDB API read token](https://www.themoviedb.org/settings/api).

```sh
TMDB_TOKEN=<token> ./gradlew :app:bootRun   # starts Postgres from app/compose.yaml, app on :8080
cd web && npm install && npm run dev         # page on :5173, /api proxied to :8080
```

Or just the page with a fake API: `cd web && npm run dev:mock`.

```sh
./gradlew build   # Java tests (Testcontainers, needs Docker), web tests + lint, and the jar
```

## Privacy

No accounts or emails. Only titles, years, ratings, what you've watched and when films were added to your watchlist are kept, and a list is deleted 30 days after its last visit.

---

This product uses the TMDB API but is not endorsed or certified by TMDB. Not affiliated with or endorsed by Letterboxd.
