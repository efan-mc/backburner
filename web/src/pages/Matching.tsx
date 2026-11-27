import { Brand } from "../components/Brand";
import { Footer } from "../components/Footer";
import { KeyCard } from "../components/KeyCard";
import { MatchGrid } from "../components/MatchGrid";
import { useCountUp } from "../lib/useCountUp";
import type { Jobs, UploadResponse } from "../types";

interface Props {
  memberId: string;
  jobs: Jobs | null;
  reconnecting: boolean;
  etaSeconds: number | null;
  upload: UploadResponse | undefined;
  onOpen: () => void;
}

const plural = (n: number, one: string, many = `${one}s`) => `${n} ${n === 1 ? one : many}`;

function etaText(jobs: Jobs | null, etaSeconds: number | null): string {
  if (!jobs) return "starting\u2026";
  if (jobs.done) return "done";
  if (etaSeconds == null) return jobs.matched + jobs.failed === 0 ? "starting\u2026" : "working\u2026";
  return etaSeconds < 90 ? `about ${etaSeconds}s left` : `about ${Math.round(etaSeconds / 60)} min left`;
}

export function Matching({ memberId, jobs, reconnecting, etaSeconds, upload, onOpen }: Props) {
  const eta = etaText(jobs, etaSeconds);
  const total = jobs?.total ?? 0;
  const shownMatched = Math.round(useCountUp(jobs?.matched ?? 0, 600));
  const shownFailed = Math.round(useCountUp(jobs?.failed ?? 0, 600));
  const shownPending = Math.round(useCountUp(jobs?.pending ?? 0, 600));
  const shownDone = Math.round(useCountUp(jobs ? jobs.matched + jobs.failed : 0, 600));
  const pct = (n: number) => `${total > 0 ? (n / total) * 100 : 0}%`;
  const done = jobs?.done === true;
  const skipped = upload?.skipped ?? [];
  const missing = upload?.missingFiles ?? [];

  return (
    <div className="screen">
      <nav className="topnav" aria-label="Main">
        <Brand />
      </nav>
      <main className="pwrap">
        <div className="pt">
          <div className="kicker">{done ? "All matched" : "Reading your list"}</div>
          <h1>{done ? "Your picks are ready" : jobs ? `Matching ${plural(total, "film")} with TMDB` : "Reading your list…"}</h1>
          {upload && (
            <p>
              {upload.watchlist} on your watchlist and {upload.rated} rated, {plural(total || upload.queued, "different film")} in
              all. Some are already in the catalogue from earlier uploads.
            </p>
          )}
          <div className="pbar">
            <div className="top">
              <span>
                <b>{shownDone}</b> of {total}
              </span>
              <span>{eta}</span>
            </div>
            <div
              className="ptrack"
              role="progressbar"
              aria-label="Matching progress"
              aria-valuemin={0}
              aria-valuemax={total}
              aria-valuenow={jobs ? jobs.matched + jobs.failed : 0}
            >
              <i style={{ width: pct(jobs?.matched ?? 0), background: "var(--color-amber)" }} />
              <i style={{ width: pct(jobs?.failed ?? 0), background: "var(--color-red)" }} />
            </div>
            <div className="legend">
              <span>
                <i style={{ background: "var(--color-amber)" }} />
                Matched <b>{shownMatched}</b>
              </span>
              <span>
                <i style={{ background: "var(--color-red)" }} />
                No match <b>{shownFailed}</b>
              </span>
              <span>
                <i style={{ background: "#3a352f" }} />
                Waiting <b>{shownPending}</b>
              </span>
            </div>
            {reconnecting && <div className="reconnect" role="status">Reconnecting…</div>}
          </div>
          <MatchGrid jobs={jobs} />
          <div className="ready">
            <button type="button" className={`primary${done ? " glow-once" : ""}`} disabled={!done} onClick={onOpen}>
              See tonight's picks
            </button>
            <span aria-live="polite">
              {!done
                ? "Ready when matching finishes"
                : (jobs?.failed ?? 0) > 0
                  ? `${plural(jobs?.failed ?? 0, "film")} couldn't be matched, they're listed on the next page`
                  : "Every film matched"}
            </span>
          </div>
        </div>
        <div className="sidecol">
          {upload?.editToken && <KeyCard memberId={memberId} editToken={upload.editToken} />}
          {(upload?.skippedRows ?? 0) > 0 && (
            <section className="notecard" aria-labelledby="skipped-h">
              <h2 id="skipped-h">Skipped {plural(upload?.skippedRows ?? 0, "row")}</h2>
              <p>These rows in your export couldn't be read, so they're left out.</p>
              {skipped.length > 0 && (
                <ul>
                  {skipped.slice(0, 6).map((s, i) => (
                    <li key={i}>{s}</li>
                  ))}
                  {skipped.length > 6 && <li>+ {skipped.length - 6} more</li>}
                </ul>
              )}
            </section>
          )}
          {missing.length > 0 && (
            <section className="notecard" aria-labelledby="missing-h">
              <h2 id="missing-h">Not in your export</h2>
              <p>We carried on without {missing.length === 1 ? "this file" : "these files"}:</p>
              <ul>
                {missing.map((m) => (
                  <li key={m}>{m}</li>
                ))}
              </ul>
            </section>
          )}
        </div>
      </main>
      <Footer />
    </div>
  );
}
