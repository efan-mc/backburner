# Backburner

[![CI](https://github.com/efan-mc/backburner/actions/workflows/ci.yml/badge.svg)](https://github.com/efan-mc/backburner/actions/workflows/ci.yml)

Get your Letterboxd watchlist off the back burner. Upload your Letterboxd export and Backburner ranks your watchlist by how much you'll enjoy each film, one pick at a time, with the reason for each.

Try it [here](https://backburner-production-9498df57.up.railway.app). No account needed, and if you don't have an export to hand, the sample watchlist is [here](https://backburner-production-9498df57.up.railway.app/m/5a3b1e00-0000-4000-8000-000000000001).

<p>
  <img src=".github/assets/picks-desktop.webp" alt="Tonight's pick on desktop: the Prisoners card predicted at 4.7 stars, with the audience score, the taste adjustment and the keyword, director and genre bars that explain it" width="74%">
  <img src=".github/assets/picks-phone.webp" alt="The phone layout: one card at a time with Not tonight, Seen it and Watch buttons" width="23%">
</p>

## What it does

1. Export your data from Letterboxd ([here](https://letterboxd.com/settings/data/), under Settings, Data). The Letterboxd app can't export, so on a phone open that page in a browser.
2. Upload the zip. Each film is matched to TMDB for its genres, keywords and director, with a progress screen while that runs.
3. Picks come up one card at a time. **Watch** it, mark it **Seen it**, or pass with **Not tonight**. Swipe on a phone; on desktop use the arrow keys, and space to flip the card.
4. Flip a card to see why it was picked: how the audience rates it, which of your tastes push it up or down, and the films you rated that taught the model those tastes.

There are two modes. **Tonight** picks from your whole watchlist. **Clear the backlog** picks only from the oldest quarter, the films you added longest ago.

Your list gets its own link, so you can share it. Changing it (marking films as seen, uploading a newer export) needs the edit key you're shown after uploading.

## How the model works

Most of whether you'll enjoy a film is whether it's any good, so the model starts from how the audience rates it and then adjusts for your taste.

**1. The audience line.** Your ratings are compared with each film's TMDB rating, and a straight line is fitted through them. That line turns a TMDB score into the stars you'd usually give a film the audience rates that highly. A generous rater gets a higher line, and a harsh one a lower line. Under 20 rated films a fitted slope is mostly noise, so the line keeps a fixed slope (half a star per TMDB point) through your average rating. 

**2. Your taste.** For each genre, keyword and director, the model takes the films you rated that have it and averages how far above or below the audience line you rated them. Tags seen on only a few films are pulled towards zero: the average is multiplied by n / (n + 4), so one film you rated a star above the line counts +0.2, and twelve such films count +0.75. 

**3. The score.** A film's score is its audience line plus its taste:

> score = audience line + 4 x (0.4 x keywords + 0.3 x director + 0.3 x genre)

Each of those three is the average of your taste for the film's tags in that group. It's an average rather than a sum, so a film with forty keywords doesn't win on numbers. The weights and the 4 were chosen by cross-validation on one person's ratings.

Prisoners, from the sample list:

```mermaid
flowchart LR
    tmdb["TMDB rating 8.1"] --> line["Audience line<br/>fitted to the ratings"]
    line --> audience["Audience 4.31"]
    genre["Genre<br/>Crime, Thriller, Drama"] --> g["+0.19"]
    keywords["Keywords<br/>kidnapping, neo-noir, ..."] --> k["+0.05"]
    director["Director<br/>Denis Villeneuve"] --> d["+0.17"]
    g --> taste["Taste +0.42"]
    k --> taste
    d --> taste
    audience --> score["For you 4.72"]
    taste --> score
```

**4. Dealing.** The top 24 films by score go into a hat, and 8 are drawn, each weighted by e^(score / 0.3). Better films usually come first, but the order changes each visit instead of always opening on the same film. Cards show between 0.5 and 5 stars, the Letterboxd scale.

<!-- Evaluation section goes here -->

## Limitations

- The weights were fitted on my personal ratings (564 films at the time) and are applied to everyone, with more users these weights may change to better suit the general audience.
- Films only. TV series in an export aren't matched, and about 1 in 100 films doesn't match TMDB, usually because Letterboxd and TMDB disagree on the year or the title.
- It ranks the films already on your watchlist. It doesn't suggest new ones.
- Under 20 rated films the audience line is a fixed-slope guess, and with no ratings the picks follow the audience alone.
- Lists are deleted 30 days after their last visit.

## Architecture

```mermaid
flowchart LR
    browser["Browser<br/>React page"]
    tmdb(["TMDB API"])
    subgraph railway["Railway"]
        api["Spring Boot API<br/>upload, picks, rate limits"]
        workers["Fetch workers<br/>virtual threads"]
        scheduled["Daily refresh<br/>30-day purge"]
        db[("PostgreSQL<br/>lists, film catalogue,<br/>fetch queue")]
    end
    browser -->|"upload, picks"| api
    api -->|"save list, queue titles"| db
    db -->|"lease titles"| workers
    workers -->|"search, details"| tmdb
    workers -->|"matched films"| db
    scheduled --> db
```

The page is built into the Spring Boot jar, so the whole thing ships as one Docker image.

- **Postgres is also the job queue.** Workers lease titles with `FOR UPDATE SKIP LOCKED`, so two workers never take the same film, and a crashed worker's titles come back when the lease runs out. `FetchQueueConcurrencyTest` proves it with two workers against a real Postgres. Workers run on virtual threads behind a semaphore, and wake as soon as an upload queues films instead of waiting for the next poll.
- **One shared film catalogue.** A film matched for one list is reused by every other list. A daily job refreshes audience ratings older than a month and film details older than 6 months, TMDB's limit for caching. The TMDB client honours `Retry-After` on a 429.
- **Upload hardening.** 20 MB upload, 200 MB uncompressed, at most 50 entries, only the three CSVs read by exact path, and per-file size and row caps, so a small zip can't inflate into millions of rows.
- **Uploads are rate limited.** One upload can cost around 1,000 TMDB calls, so each IP gets 10 an hour, everyone together 100 an hour, and at most 4 run at once. A busy server answers 503 with `Retry-After` instead of queueing.
- **Edit keys.** 256 random bits, stored only as a SHA-256 hash and compared in constant time. Two re-uploads of the same list are serialised with `SELECT ... FOR UPDATE` on the list's row, which `ConcurrentReuploadTest` reproduces.
- **Retention.** A nightly job deletes lists idle for 30 days. The sample list is exempt.

## Stack

| Part | Tech |
|---|---|
| Backend | Java 21, Spring Boot 4.2, JdbcClient, Flyway |
| Database | PostgreSQL 18 (also the job queue, via `SKIP LOCKED`) |
| Frontend | React 19, TypeScript, Vite, Tailwind, TanStack Query, Motion |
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

Errors are JSON problem details.

## Run it locally

Needs JDK 21 and Docker. Gradle downloads its own Node for the front end. You'll also need a TMDB API read token, which you can get [here](https://www.themoviedb.org/settings/api).

```sh
TMDB_TOKEN=<token> ./gradlew :app:bootRun   # starts Postgres from app/compose.yaml, app on :8080
cd web && npm install && npm run dev         # page on :5173, /api proxied to :8080
```

Or just the page with a fake API: `cd web && npm run dev:mock`.

```sh
./gradlew build   # Java tests (Testcontainers, needs Docker), web tests + lint, and the jar
```

The front-end scripts and the Playwright browser tests are described in [web/README.md](web/README.md).

## Privacy

No accounts or emails. Only titles, years, ratings, what you've watched and when films were added to your watchlist are kept, and a list is deleted 30 days after its last visit.

## How it was built

Claude Code wrote much of the React front end. All of the front end was designed, tested and signed off by me.

---

This product uses the TMDB API but is not endorsed or certified by TMDB. Not affiliated with or endorsed by Letterboxd.
