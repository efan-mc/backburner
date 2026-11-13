# Tonight's Reel — Design

*Letterboxd watchlist ranker · Efan McComas · 19 August 2026*

Supersedes `tonights-reel-handoff.md`. That document was design-and-feasibility output from a prior session; this one folds in the ten decisions taken on 19 Aug and the data facts verified against a real export the same day. Where the two disagree, this document wins.

**Amended 13 November 2026 — see §11.** The model changed shape after the first evaluation (§11.1), which revises §5.2, §5.4, §5.5 and §6; the remaining build was re-scoped (§11.3) and §10's sequence is replaced by §11.4. Where §11 disagrees with an earlier section, §11 wins.

---

## 1. Goal

A free public web app that answers "what do I watch tonight?" from a person's Letterboxd watchlist. The user uploads their Letterboxd export, each film is enriched with TMDB metadata, and the app returns **one ranked pick with a visible reason**, weighted by the user's own ratings history.

**The pick is the product.** Filtering is not. Letterboxd already offers decade/genre/length filtering free on any watchlist, and streaming-service filtering is their paid Pro feature. What Letterboxd does not do is *rank* your watchlist against your own taste, or surface how long a film has sat there. Those two things are the entire value proposition.

Secondary goal: portfolio piece for backend SWE grad applications. The differentiating story is **judgment under changing constraints** and **a shipped product with real users** — not architecture, which `wiki-crawler` already demonstrates. The evaluation harness (§6) is the part that makes this not-another-CRUD-app; protect it.

### Non-goals

- Rebuilding what Letterboxd gives away free: decade/genre/length filters, shuffle.
- Streaming-availability filtering. This is Letterboxd's Pro feature and the exact thing their API terms protect.
- Accounts, authentication, or any Spring Security surface.
- Syncing state back to Letterboxd. "Seen it" is a layer on top, not a write.
- Any Rust. The scoring core may be swapped for a Rust service during placement year as v2 — "replaced the hot path in a live service" is the better story than starting there.

---

## 2. Decisions resolved 19 Aug 2026

The handoff left eight open questions in its §7 plus two floating items in §5. All ten are now closed.

| # | Question | Decision |
|---|---|---|
| 1 | Backlog pool: fixed >1yr vs oldest quartile | **Oldest quartile.** Always non-empty and sanely sized regardless of account age; a fixed 1-year gate gives new accounts a blank screen. |
| 2 | Evaluation split strategy | **5-fold cross-validation over all ratings, Spearman primary, MAE reported alongside.** See §6. |
| 3 | Cold-start threshold | **Derived from score spread**, not a ratings count. See §5.4. |
| 4 | Rewatches / watched exclusion | **Hard-exclude, no rewatch mode.** Films in `watched.csv` never enter the pool. |
| 5 | Multiple uploads over time | **Replace wholesale, after validation.** Atomic swap. See §7.3. |
| 6 | Malformed zip UX | **Hybrid: reject fatal, skip-and-report rows.** See §7.2. |
| 7 | Name collision check | Not a design question. Search before the repo name sticks; blocks nothing. |
| 8 | Poster usage | **Hotlink the TMDB image CDN.** Image URLs carry no API key and TMDB's guidelines expect direct use; proxying buys only bandwidth cost and a cache to maintain. `w342` for the pick, `w154` for lists. |
| — | Runtime term (orphaned when blended scoring died) | **Hard filter only.** Director takes the fourth why-panel bar. See §5.3. |
| — | Snapshot / profile retention | **30-day TTL from last visit.** See §7.4. |

Two items the handoff listed as floating are **moot** on a CSV-only build and are not decided here: the scrape refresh window (there is no scraper) and catalog retention policy (the catalog holds no personal data and is never deleted).

---

## 3. Verified data facts

Measured against a real export (`letterboxd-emuck-2026-08-19`), not assumed. Numbers drifted slightly from the handoff's — it cited 322 watchlist / 577 ratings.

**Shape:** 321 watchlist entries · 579 ratings · 580 watched · 149 diary entries · 21 reviews.

**Schemas:**
```
watchlist.csv   Date, Name, Year, Letterboxd URI
ratings.csv     Date, Name, Year, Letterboxd URI, Rating
watched.csv     Date, Name, Year, Letterboxd URI
diary.csv       Date, Name, Year, Letterboxd URI, Rating, Rewatch, Tags, Watched Date
```

**`(Name, Year)` is a clean primary key.** Zero duplicate keys across watchlist, ratings, and watched. Zero non-numeric `Year` values across ~900 rows. The whole matching strategy rests on this, and it holds.

**Ratings distribution:** mean **3.364**, stdev **0.929**, half-star scale 0.5–5.0. Wide enough to drive a ranker.

**Decade means** — the signal the model exists to capture:

| Decade | n | mean |
|---|---:|---:|
| 1930s | 2 | 2.25 |
| 1940s | 4 | 2.25 |
| 1950s | 7 | 2.86 |
| 1960s | 11 | 3.50 |
| 1970s | 17 | 4.00 |
| 1980s | 47 | 3.63 |
| 1990s | 70 | 3.56 |
| 2000s | 135 | 3.34 |
| 2010s | 209 | 3.19 |
| 2020s | 77 | 3.51 |

The 1930s bucket holds **2 films**, not the 4 the handoff assumed. This is not a problem — it is the shrinkage term working as designed. At k=4, n=2 yields a factor of 2/(2+4) = 0.33, damping the −1.11 raw deviation to −0.37. It does, however, confirm that decade-stratified folds were never feasible, which is part of why §6 uses plain k-fold.

**Set relationships:**
```
watchlist ∩ rated    = 0
watchlist ∩ watched  = 0
rated \ watched      = 0     (every rated film is also in watched)
watched \ rated      = 1
```

**Consequence — hard-exclusion is untestable on this export.** Since `watchlist ∩ watched = 0`, the exclusion rule from decision #4 does literally nothing on Efan's data. It must be covered by a synthetic fixture or it ships unverified. Logged as a risk in §9.

**Export structure is richer than the handoff assumed: 16 CSV files, not 5.** There are `deleted/`, `orphaned/`, and `likes/` subdirectories, containing among others `deleted/diary.csv` and `orphaned/diary.csv`. Zip parsing must therefore match **exact root-level paths**, never basenames — a basename match would read deleted entries as live ones. This drives §7.2.

**Watchlist ageing:** date-added spans 2024-10-22 → 2026-08-19. The oldest-quartile cutoff falls at 2025-07-04 (80 films), close enough to the >1-year line to confirm the quartile rule is not producing a wild pool on real data.

**Unused signal:** `diary.csv` carries a `Rewatch` column across 149 entries. A rewatch is a strong positive taste signal. Deliberately not used — ratings already capture preference, and every added signal must earn its place in the evaluation (§6).

---

## 4. Architecture

One Spring Boot deployable, Java 21, Gradle. The internal seam is drawn by **data ownership, not technical tier**:

- **Catalog plane** — `films`, `film_fetch_queue`. Shared, permanent, grows more valuable with every user, holds no personal data, never deleted.
- **Member plane** — `watchlist_snapshots` (timestamped), `taste_profiles`. Per-user, expiring, TTL'd.

**Ports at the edges only.** `WatchlistSource` (CSV adapter) and `FilmMetadataSource` (TMDB). A scrape adapter is *not* built; the port exists so that if it ever were, deleting it leaves the product intact.

**Postgres is both store and work queue.** `film_fetch_queue` is drained via `SELECT … FOR UPDATE SKIP LOCKED`. No Redis, no in-memory job state — it survives redeploys and gives free dedupe of concurrent requests for the same film. This is the deliberate "why not Redis" interview answer.

**Virtual threads plus a semaphore** for outbound TMDB concurrency. The semaphore is the rate limiter; virtual threads bound nothing. `java.net.http.HttpClient` for fetching. No Jsoup — there is no HTML to parse on a CSV-only build.

**Rank in the JVM, not SQL.** `scoreFilm` stays a pure function over records: unit-testable, iterable, and portable to Rust later.

**Hard filters strictly separated from soft ranking**, as two visible stages: `survivors` → `ranked`. Hard filters are runtime, language, and excluded genres.

**Async job model.** `/jobs/{id}` polling, partial results returned immediately, the list thickens as enrichment completes. A fresh snapshot serves stored data in milliseconds.

**Split `metadata_fetched_at` from `rating_fetched_at`.** Genre/keyword/runtime are effectively immutable; TMDB's community rating drifts and needs a TTL. The cache is not uniformly permanent.

**Taste profiles are keyed to a browser token / shareable URL, never a typed username** — otherwise anyone can poison anyone's profile.

**Deploy:** backend on Fly.io or Railway with **one pinned machine, no scale-to-zero** (it kills in-flight jobs). Postgres hosted separately (Neon/Supabase) so the catalog never has to migrate. Frontend on Cloudflare Pages. The TMDB token lives backend-only; the frontend never calls TMDB directly.

---

## 5. Scoring model

### 5.1 Two modes, one scoring function, two candidate pools

Ageing is never a score term — it defines eligibility. This is what killed the blended score and the weight-fighting that came with it.

- **Tonight's pick** — pool is the whole watchlist after hard filters; pick is the highest taste score.
- **Clear the backlog** — pool is the **oldest quartile by date-added**; pick is the highest taste score within it. Pitch: *"the oldest thing on your list you'll actually enjoy."*

### 5.2 Tag-affinity over four namespaces

Genre, TMDB keyword, decade, director. Keywords (10–20 per film: "hitman", "dark comedy", "heist") capture adjacency that genre cannot — *Snatch* → *In Bruges* are both merely Crime/Comedy by genre.

```
a(t)         = (n_t / (n_t + k)) · (m_t − μ)          # shrunk, signed affinity; k ≈ 4
predicted(f) = μ + w_g·avg a(genres) + w_k·avg a(keywords)
                 + w_d·a(decade)     + w_dir·a(director)
```

where μ is the user's overall mean (3.364 for Efan) and `m_t` is the mean rating of films carrying tag `t`.

**Average within a namespace, never sum** — otherwise metadata-rich films win on tag count alone.

Shrinkage does three jobs at once: long-tail keywords self-regulate with no manual min-count rule; negative taste works for free (a genre sitting 1.1 below the mean pushes films down); and cold start degrades honestly (no ratings → all `a(t)` = 0 → `predicted` = μ for everything).

**Keep it at four namespaces.** Cast, composer, and embeddings are addable and mostly noise at 579 ratings. Every addition must earn its place in the evaluation.

### 5.3 Runtime is a filter, not a term

"I have 90 minutes" filters the pool. Runtime is displayed as a fact, never as a score contribution. The why-panel's four bars are therefore **genre / keyword / decade / director** — exactly the four namespaces the score is made of, which keeps the panel honest. The prototype's "Length" bar is dropped.

If the evaluation returns `w_dir` at or near zero, dropping to three bars is a legitimate outcome, not a failure — most directors appear once or twice in 579 ratings.

### 5.4 Cold start is derived, not gated

No minimum ratings count. Compute `max(predicted) − min(predicted)` across the survivor pool; if the spread is under **0.25 stars**, the UI says *"not enough signal yet — showing oldest first."*

This falls out of the model rather than being tuned, degrades continuously, and has a property a count-based gate lacks: it also catches the user with 200 ratings and genuinely flat taste, whom a "rate 30 films" threshold would wave straight through.

### 5.5 The why-panel is generated from the score

`predicted(f)` is a sum of per-tag contributions, so the top contributors *are* the explanation: *"you rate hitman films 4.3 and the 70s at 4.0, against your 3.4 average."* No separate explanation logic to drift out of sync with the ranking.

### 5.6 "Not tonight" steers, it doesn't skip

Softmax-sample from the top 8 with a temperature rather than taking the argmax. Otherwise rejecting *In Bruges* simply serves *The Nice Guys* — same tags, same complaint. Optionally damp the rejected film's keywords for the remainder of the session.

---

## 6. Evaluation

This is the part that distinguishes the project. Protect the time.

**Method: 5-fold cross-validation over all 579 ratings.** Grid-search `w_g, w_k, w_d, w_dir` inside each fold; report the mean and spread across folds. A single 80/20 split would fit the weights to the split and report an optimistic number — with 579 ratings that number would not survive scrutiny in an interview. Folds are random; decade-stratified folds are impossible when the thinnest decade holds 2 films (§3).

**Primary metric: Spearman rank correlation.** Ranking is the actual product — ordering *In Bruges* above *The Nice Guys* matters, predicting 3.4 versus 3.5 does not. **MAE reported alongside** as the interpretable secondary.

**Baselines, all of which the model must beat:** global mean (predict μ for everything), decade mean, and TMDB community rating.

**Grid:** simplex over the four weights at 0.1 resolution ≈ 286 combinations × 5 folds ≈ 1,430 scorings of 579 films. Milliseconds in the JVM; the cost here is entirely the TMDB enrichment that precedes it.

**Prerequisite:** all 579 rated films must be enriched with TMDB genres and keywords before any model work begins. That is ~579 search calls plus ~579 keyword calls, semaphore-limited, cached to Postgres once. No sampling — 5-fold CV needs the full set.

**The weights are a finding, not a configuration value.** "Keywords carried twice genre's signal" is the interview material. Do not hand-tune them.

---

## 7. Ingestion

### 7.1 Accept the raw export zip

Never make users unzip and hunt for files. The upload endpoint takes the `.zip` exactly as Letterboxd emits it.

**Required:** `watchlist.csv`. Missing or unreadable is fatal — there is no product without it.
**Optional:** `ratings.csv` (absent → cold-start path, §5.4) and `watched.csv` (absent → no exclusion, stated in the UI rather than silently skipped).

All three are matched by **exact root-level path**. Never by basename: the export contains `deleted/diary.csv` and `orphaned/diary.csv`, and a basename match would read deleted entries as live ones (§3).

### 7.2 Failure modes

Hybrid posture — fatal at the file level, forgiving at the row level:

- Missing/unreadable `watchlist.csv` → reject the upload with a specific message naming what was wrong.
- Unexpected header shape → reject. Silently ranking 4 films because Letterboxd changed their format is the worst outcome.
- Individual unparseable rows → skip, count, and surface: *"read 321 films, skipped 3 rows."*
- Zero data rows in `watchlist.csv` → reject; treat as an empty watchlist, not an error condition to paper over.

**Upload hardening is not optional on a public endpoint:** 20 MB compressed cap, 200 MB uncompressed cap, 50-entry cap, reject any entry whose normalised path escapes the extraction root (zip-slip), and read only the three named entries. A real export is a few hundred KB, so these limits are generous by three orders of magnitude.

### 7.3 Re-uploads replace, they do not merge

Every Letterboxd export is a complete snapshot, not a delta, so merging would invent conflict-resolution rules for a problem that does not exist. Validate the incoming zip fully, then swap atomically — a malformed second upload must never be able to destroy a good first one.

### 7.4 Retention

**30-day TTL from last visit.** A scheduled job deletes `watchlist_snapshots` and `taste_profiles` where `last_seen_at < now() - interval '30 days'`. The profile lives as long as someone is using it and is purged a month after they stop.

Short enough to state plainly in a one-paragraph privacy note; long enough that a returning user's shareable link still works. The catalog plane is untouched by this — it holds no personal data.

---

## 8. Legal posture

Not legal advice; the reasoning is recorded so it does not have to be re-derived.

**Do not apply for the Letterboxd API.** Their policy explicitly excludes data-analysis, visualisation, recommendation, LLM-related, and personal projects, plus anything recreating paid-tier features. This project matches on several counts.

**Do not scrape.** The CSV-only build means Letterboxd contact is **zero requests**. This is not merely polite — it removes the ToS breach, removes the UK GDPR exposure of storing watchlists belonging to people who never consented, and removes the "competing business" clause risk created by the Pro-tier overlap. The upload-first path also gets *better* data than scraping could: date-added and personal ratings appear only in the export.

**Do not pre-seed the catalog by walking popular Letterboxd films** — that is proactive crawling and database-right extraction territory. Seed from TMDB's popular endpoint if warming is ever wanted.

**Resolve films by title+year against TMDB search.** Letterboxd's film IDs are their own and do not correspond to TMDB's; `tmdb_id` appears only on the film page, and fetching it would reintroduce the two-hop chain that title+year matching eliminates entirely.

**TMDB attribution is required from day one:** the footer must carry *"This product uses the TMDB API but is not endorsed or certified by TMDB"* plus their logo. Use the **v4 Read Access Token** in an `Authorization: Bearer` header, not the v3 query-string key.

---

## 9. Risks and open items

**Title+year → TMDB match accuracy is the riskiest unknown, and it is day-1 work.** Remakes, same-title-same-year collisions, punctuation (*Adaptation.*), foreign-language titles, multi-part films. Unknown until the harness runs against the real 321. **Decision gate: if the match rate lands near 85% rather than ~98%, the matching strategy is redesigned before anything else gets built.**

**Hard-exclusion ships unverified unless a fixture is written.** `watchlist ∩ watched = 0` on the only real export available (§3), so the rule cannot be exercised by Efan's own data. Needs a synthetic fixture with deliberate overlap.

**The "week or two" estimate is untested.** It covers ten working days across matching, enrichment, model, evaluation, API, frontend, and deploy. The evaluation day is the one that will be squeezed, and it is the one that carries the portfolio value. If something has to give, cut frontend polish.

**Deferred, correctly:** rewatch signal from `diary.csv`; cast/composer/embedding namespaces; the backlog-pool threshold revisit once real uploads from other users are visible.

**Not blocking:** name collision check for "Tonight's Reel" (alternates: "Watchlist Roulette", "Reel Tonight").

---

## 10. Build sequence

Prerequisites, both Efan's, ~10 minutes total: create the empty GitHub repo `efan-mc/tonights-reel`; request a TMDB Developer key (instant, Settings → API → Developer) and grab the v4 token; verify it with a curl against `search/movie`.

| Days | Work | Gate |
|---|---|---|
| 1–2 | **Matching harness.** Plain Java `main`, no Spring. Reads `watchlist.csv`, hits TMDB search on title+year, prints a confidence report (exact / ambiguous / failed). Run against the real 321; eyeball every failure. | **Match rate ~98%, or matching gets redesigned before anything else.** |
| 3–4 | Enrich all 579 rated films with TMDB genres and keywords (extend the harness). Build the four-namespace affinity model plus the 5-fold evaluation with grid-searched weights. | Model beats all three baselines on Spearman. **Protect this day.** |
| 5–6 | Spring API: upload endpoint accepting the raw zip, catalog + member plane schema, job model, TTL purge job. | |
| 7–8 | Frontend: pick-first layout, four why-bars, "Seen it", "Not tonight". | |
| 9–10 | Deploy (pinned machine, external Postgres, CF Pages), TMDB footer attribution, post to r/Letterboxd on a Sunday evening. | Launch is part of the plan, not an afterthought. |

The prototype from the prior session (`watchlist-picker-prototype.jsx`) was not preserved and will need rebuilding at day 7 — no great loss, since its `FILM_META` stub object is exactly what the real TMDB client replaces.

---

## 11. Addendum — 13 November 2026

Days 1–4 are done (commits `7718b72`..`e909b00`, 63 tests). Match rate 98.7% / 99.3% excluding TV, so the day-2 gate passed without a redesign. This section records what the evaluation changed, what the review of the remaining plan found, and the re-scoped build.

### 11.1 The model is a residual model now

**§5.2's pure tag-affinity model failed the §6 gate.** Nested 5-fold CV over 564 enriched ratings: model 0.577 Spearman against TMDB's own rating at **0.755**. The tag model could see *what kind* of film it was but not *whether it was good*, and this user's ratings track crowd quality strongly. The fix keeps every affinity idea and changes what they measure:

```
baseline(f) = α + β · tmdb(f)                     least squares, fitted on the training fold
a(t)        = (n_t / (n_t + k)) · mean residual    residual = rating − baseline, k = 4
predicted   = baseline(f) + λ · Σ_ns w_ns · avg a(tags of f in ns)
```

Affinities are now *disagreements with the crowd*: "+drugs/addiction, +Safdie, −DCEU" rather than "+1970s" (which turned out to be mostly crowd quality). λ is a taste scale searched alongside the simplex, {0, 0.5, 1, 1.5, 2, 3, 4, 6, 8}; λ = 0 is the crowd line alone, so the grid choosing λ = 4–6 in every fold is itself evidence that taste adds signal.

**Result (nested CV, seed 42, k = 4):** model **0.807 ± 0.018** Spearman / 0.448 MAE; crowd line 0.761 / 0.472; raw TMDB 0.755 / 0.597; decade mean 0.236; global mean 0. The model beats the crowd line in **all five outer folds** (+0.037, +0.096, +0.051, +0.019, +0.029; the harness now prints mean ± sd of this paired gain). Shipping weights from plain CV over everything: **g = 0.3, kw = 0.4, dec = 0.0, dir = 0.3, λ = 4**. k is flat from 1 to 8. Selection optimism (0.812 plain vs 0.807 nested) is 0.005.

**Decade collapsed to zero once the crowd was in**, exactly the §5.3 contingency: the why-panel has **three** taste bars.

**Cold start (replaces §5.4).** Least squares on a handful of points is unstable: two ratings can fit a slope of 2 and predict 7 stars. `TasteProfile` now uses a prior slope of 0.5 (one star per two TMDB points) through the user's mean point until there are **20** TMDB-rated ratings, and the same prior when the crowd ratings are flat. With no ratings at all the baseline is `tmdb / 2`: **cold start ranks by the crowd**, and the UI says "no ratings yet — ranking by TMDB rating" instead of falling back to oldest-first. The 0.25-star spread rule stays as the low-signal message for users whose taste genuinely adds nothing. Both paths are unit-tested; the evaluation is unaffected because every training fold has ~450 rated films.

**Why-panel (replaces §5.5).** The explanation has to show the baseline first or it lies by omission — most of a prediction is the crowd line. Format: *"TMDB rates it 7.8, which for you usually means 3.8. Your taste adds +0.4: heist, hitman, Guy Ritchie."* Then the three namespace bars. This also explains to the user *why TMDB alone wasn't enough*, which is the project's story.

**Baselines (amends §6).** Four, not three: global mean, decade mean, raw TMDB, and the fitted crowd line. The crowd line is the one that matters; beating raw TMDB with a model that contains TMDB proves little.

### 11.2 Review findings on the remaining plan

Ordered by effect on what a recruiter sees.

1. **Nothing was visible.** No README, `docs/` was gitignored so the spec never reached GitHub, tests sat in the default package, no CI, `.iml` tracked. Fixed on 13 Nov except the git operations (`git rm --cached tonights-reel.iml`, `git add docs .github`).
2. **The demo is dead without an export.** Recruiters have no Letterboxd zip. A **"try it with a sample watchlist"** button backed by a pre-loaded snapshot is mandatory, not polish. The original plan had no such thing.
3. **One user's weights.** Fitted on 564 ratings from one person and applied to everyone. The README must say so. Cheap upgrade: run the harness on one consenting friend's export and report model vs crowd line on their ratings; if it holds, "weights transferred to a second user" is the strongest line in the project, and if it doesn't that is an honest finding. Delete their files afterwards.
4. **A public upload endpoint spends the TMDB token.** One upload is up to ~1,100 TMDB calls. Per-IP rate limit on upload plus a global in-flight cap, or a script kills the demo the week of interviews.
5. **Service-side TMDB client needs 429 handling** (honour `Retry-After`, bounded retries). The harness client throws on any non-200, which was fine for an offline run and is not fine for a service.
6. `MatchRule.ORIGINAL_TITLE` was never implemented and is removed; `releaseYear` parsing was duplicated and now lives in `ReleaseDate`.

### 11.3 Scope: what ships in v1

The §10 estimate of six days for the API, frontend and deploy was off by the same factor as "a week or two" was for the whole thing. v1 is trimmed to what is cheap **and** carries interview weight:

**Kept.** Spring Boot 3 + Postgres + Flyway. Zip upload with the §7.2 hardening (20 MB / 200 MB / 50 entries / zip-slip / exact paths). `film_fetch_queue` drained with `SELECT … FOR UPDATE SKIP LOCKED` by virtual-thread workers behind a semaphore, with **one Testcontainers test proving two workers never take the same row** (that test *is* the "why not Redis" answer). `/jobs/{id}` polling. Tonight and backlog pools. Baseline-first why-panel with three bars. Sample-data button. 30-day TTL purge as one `@Scheduled` method. Rate limiting. Watched-overlap synthetic fixture for hard exclusion (§9). Actuator health. TMDB attribution.

**Cut to v1.1.** Hard filters (runtime, language, excluded genres). React and the second deploy target: v1 serves **one static HTML + JS page from Spring**, one deployable. Session-side softmax state: the client passes `exclude=` ids back and the server samples from the top 8 minus those.

**Deploy.** One container on a small paid VM with managed Postgres (Fly/Railway/Hetzner plus Neon, or similar); the homelab is not used for the public link because its reboot history is not what a CV link should depend on.

### 11.4 Build sequence (replaces §10)

Evenings are ~2–3 hours. Estimates assume Claude Code writes the Spring plumbing and Efan reviews; Spring is not new learning here (wiki-crawler, URL shortener). Add roughly 80% if Efan types everything.

| # | Work | Evenings | Gate |
|---|---|---:|---|
| 1 | Repo hygiene: tests into `com.efang`, toolchain, GitHub Actions, un-ignore `docs/`, drop `.iml`. **Done 13 Nov** bar the git commands. | 0.5 | CI badge green on GitHub. |
| 2 | Model fixes: cold-start prior, paired-gain line, `ReleaseDate`, this addendum. **Done 13 Nov.** | 0.5 | Harness re-run gives identical evaluation numbers. |
| 3 | Efan rewrites `Metrics` from scratch against the existing tests. `Evaluation` rewrite deferred to pre-interview drilling. | 1 | Tests green without reading the old version. |
| 4 | Spring skeleton: Boot, Postgres via Docker Compose, Flyway, `films` + `film_fetch_queue` + `watchlist_snapshots` + `taste_profiles`, Testcontainers wiring. | 1 | |
| 5 | Upload: zip hardening, exact-path CSV reads, validate-then-swap, unmatched titles reported back. | 1.5 | Fixtures for every §7.2 failure mode, plus the watched-overlap fixture. |
| 6 | Queue + workers: `SKIP LOCKED` drain, virtual threads + semaphore, 429 handling, split metadata/rating fetched-at, `/jobs/{id}`. | 2 | Two-worker no-double-take test. |
| 7 | Pick: profile build on upload, tonight/backlog pools, cold-start and low-signal paths, softmax over top 8 minus excludes, baseline-first why-panel JSON. | 1 | |
| 8 | Page: upload, sample-data button, pick card, three bars, Seen it / Not tonight, unmatched list, TMDB footer. | 1.5 | Works at phone width. |
| 9 | Deploy: container, managed Postgres, rate limiting, health, TTL purge, env-only token. | 1 | Sample flow works from a clean browser. |
| 10 | README: pitch, live link, evaluation table, the lost-to-TMDB story, findings, limitations, run instructions, a one-line tooling note. r/Letterboxd post on a Sunday evening. CV block uncommented. | 1 | |
| — | Optional: second user's export through the harness. | 0.5 | |

**Total: ~11 evenings, ~25–30 hours.** At three evenings a week that is four weeks; at the project's historical cadence, six to eight. Typing everything himself: ~20 evenings.
