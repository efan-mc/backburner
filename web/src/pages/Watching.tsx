import { lazy, Suspense, useEffect, useState } from "react";
import { Brand } from "../components/Brand";
import { Footer } from "../components/Footer";
import { Poster } from "../components/Poster";
import { copyText, pickLink } from "../lib/clipboard";
import { clock, runtime, stars } from "../lib/format";
import { backdropBg } from "../lib/images";
import { useToast } from "../lib/toast";
import { useReducedMotion } from "../lib/useReducedMotion";
import type { Card } from "../types";

// Decoration only. If its file can't be fetched (a redeploy renamed it, a dropped connection) the page shows without it
const Confetti = lazy(() =>
  import("../components/Confetti")
    .then((m) => ({ default: m.Confetti }))
    .catch(() => ({ default: () => null })),
);

interface Props {
  memberId: string;
  card: Card;
  onBack: () => void;
}

export function Watching({ memberId, card, onBack }: Props) {
  const toast = useToast();
  const reduced = useReducedMotion();
  const [now] = useState(() => Date.now());
  const length = runtime(card.runtimeMinutes);
  const ends = card.runtimeMinutes ? clock(new Date(now + card.runtimeMinutes * 60_000)) : null;

  useEffect(() => {
    window.scrollTo(0, 0);
  }, []);

  const share = async () => {
    const ok = await copyText(pickLink(memberId, card.tmdbId));
    toast(ok ? "Link to tonight's pick copied" : "Couldn't copy the link");
  };

  return (
    <div className="screen watching">
      {!reduced && <div className="lights-down" aria-hidden="true" />}
      {!reduced && <div className="curtain" aria-hidden="true" />}
      <nav className="topnav" aria-label="Main">
        <Brand />
      </nav>
      <main className="wwrap">
        <article className="wcard" aria-labelledby="watching-h">
          {/* Phones only: the wide still on top, so the poster below it never has to be cropped */}
          <div className="wbackdrop" aria-hidden="true" style={{ background: backdropBg(card.tmdbId, card.backdropPath) }} />
          <Poster tmdbId={card.tmdbId} posterPath={card.posterPath} className="wposter" title={card.title} />
          <div className="wbody">
            <div className="kicker">Tonight you're watching</div>
            <h1 id="watching-h">{card.title}</h1>
            <div className="meta" style={{ fontSize: 13 }}>
              {card.year != null && <span>{card.year}</span>}
              {card.year != null && card.director && <span className="sep" />}
              {card.director && <span>{card.director}</span>}
            </div>
            {card.overview && (
              <p className="overview" style={{ fontSize: 14 }}>
                {card.overview}
              </p>
            )}
            <div className="wfacts ticket">
              <div>
                <small>Runtime</small>
                <b>{length ?? "–"}</b>
              </div>
              <div>
                <small>Ends around</small>
                <b>{ends ?? "–"}</b>
              </div>
              <div>
                <small>For you</small>
                <b className="pos">{stars(card.predicted)}</b>
              </div>
            </div>
            <div className="wcta">
              <button type="button" className="secondary" onClick={onBack}>
                Back to your picks
              </button>
              <button type="button" className="primary" onClick={() => void share()}>
                Share pick
              </button>
            </div>
          </div>
        </article>
      </main>
      <Footer />
      {!reduced && (
        <Suspense fallback={null}>
          <Confetti />
        </Suspense>
      )}
    </div>
  );
}
