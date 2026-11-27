import { useState } from "react";
import { capitalise, clock, onListFor, ratingStars } from "../lib/format";
import type { Card } from "../types";

/** Desktop card back: the rated films behind the pick, then how long it's waited and when it would end. */
export function BecauseYouRated({ card }: { card: Card }) {
  const [now] = useState(() => Date.now());
  const onList = onListFor(card.dateAdded, now);
  const ends = card.runtimeMinutes ? clock(new Date(now + card.runtimeMinutes * 60_000)) : null;
  // Defensive: older API builds may not send the field yet.
  const rated = (card.becauseYouRated ?? []).slice(0, 3);
  return (
    <div className="backbody back-desk" data-testid="back-desk">
      <h2>
        {card.title}
        {card.year != null && <span className="yr">{card.year}</span>}
      </h2>
      {card.overview && <p className="byr-overview">{card.overview}</p>}
      <h3 className="byr-h">Because you rated</h3>
      {rated.length === 0 ? (
        <p className="why">Nothing you've rated shares its strongest tags yet</p>
      ) : (
        <ul className="byr">
          {rated.map((r) => (
            <li key={`${r.title}-${r.year ?? ""}`}>
              <div className="byr-top">
                <span className="byr-t">{r.title}</span>
                {r.year != null && <span className="yr">{r.year}</span>}
                <b className="byr-r" aria-label={`rated ${r.rating.toFixed(1)} stars`}>
                  {ratingStars(r.rating)}
                </b>
              </div>
              {r.tags.length > 0 && <div className="byr-tags">{r.tags.slice(0, 2).map(capitalise).join(" · ")}</div>}
            </li>
          ))}
        </ul>
      )}
      {(onList || ends) && (
        <div className="byr-facts">
          {onList && (
            <span>
              On your list <b>{onList}</b>
            </span>
          )}
          {ends && (
            <span>
              Ends around <b>{ends}</b>
            </span>
          )}
        </div>
      )}
    </div>
  );
}

/** Phone card back: one compact line, first two only; CSS truncates with an ellipsis. */
export function BecauseLine({ card }: { card: Card }) {
  const two = (card.becauseYouRated ?? []).slice(0, 2);
  if (two.length === 0) return null;
  const text = `Because you rated ${two.map((r) => `${r.title} ${ratingStars(r.rating)}`).join(", ")}`;
  return (
    <p className="byr-line back-phone" title={text} data-testid="because-line">
      {text}
    </p>
  );
}
