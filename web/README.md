# Backburner — web

React 19 + TypeScript + Vite front end. `npm run build` writes `dist/`, which the Gradle build copies into the Spring jar.

| Script | What it does |
|---|---|
| `npm run dev` | Vite dev server, `/api` proxied to `http://localhost:8080` (or `API_TARGET`) |
| `npm run dev:mock` | Dev server with the in-browser mock API (`VITE_MOCK=1`) |
| `npm run build` / `build:mock` | Production build to `dist/` / mock build to `dist-mock/` |
| `npm run preview:mock` | Serve `dist-mock/` on :4174 |
| `npm test` | Vitest unit and component tests (not the browser tests) |
| `npm run typecheck`, `npm run lint` | `tsc` and ESLint |
| `npm run e2e` | Playwright smoke test against `E2E_BASE_URL` (default `http://localhost:4174`) |
| `npm run e2e:mock` | Builds the mock bundle, starts the preview server and runs the smoke test |

Mock upload file names steer the fake API: `bad` → 400, `big` → 413, `busy` → one 503, `limit` → 429, `cold` / `low` → the two signal states. The sample member's id is `sample`.

## Browser tests

The smoke test (`e2e/smoke.spec.ts`) runs a desktop and a mobile (Pixel 7, touch) project: landing → upload → matching → picks → flip → swipe left → seen → backlog → watch → back → sample list → unknown member.

`e2e/tilt.spec.ts` checks the hover tilt stays within its 3 degrees. Its runaway only ever showed in Firefox, so it needs the Firefox project to mean anything.

```sh
npx playwright install chromium   # once, downloads the browser Playwright expects
npm run e2e:mock                  # against the mock build
E2E_BASE_URL=http://localhost:8080 npm run e2e   # against a running app (bootRun or the Docker image)
```

To use a Chromium you already have instead of downloading one, set `PW_CHROMIUM_PATH=/path/to/chrome`. Set `PW_FIREFOX_PATH=/path/to/playwright/firefox` to add a desktop Firefox project (skipped when unset).

The upload fixture `e2e/fixtures/letterboxd-export.zip` is a fake export in Letterboxd's CSV layout (no personal data); `web/.gitignore` re-includes it because the repo ignores `*.zip`.
