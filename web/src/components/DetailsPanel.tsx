import { AnimatePresence, motion } from "motion/react";
import { Fragment, type ReactNode } from "react";
import { runtime, stars } from "../lib/format";
import { orderedNamespaces } from "../picks/explain";
import type { Card, Mode } from "../types";
import { NamespaceRow, WhyRows } from "./WhyParts";

interface Props {
  card: Card | null;
  mode: Mode;
  position: { index: number; of: number };
}

/** Desktop-only panel right of the stack; hidden under 1000px by CSS. Cross-fades between films. */
export function DetailsPanel({ card, mode, position }: Props) {
  return (
    <div className="details">
      <AnimatePresence mode="wait" initial={false}>
        {card && (
          <motion.div
            key={card.tmdbId}
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.2, ease: "easeOut" }}
          >
            <Details card={card} mode={mode} position={position} />
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}

function Details({ card, mode, position }: { card: Card; mode: Mode; position: Props["position"] }) {
  const length = runtime(card.runtimeMinutes);
  const namespaces = orderedNamespaces(card);
  const groups: { key: string; node: ReactNode }[] = [];
  if (card.year != null) groups.push({ key: "y", node: <span>{card.year}</span> });
  if (length) groups.push({ key: "r", node: <span>{length}</span> });
  if (card.genres.length > 0)
    groups.push({
      key: "g",
      node: card.genres.map((g) => (
        <span key={g} className="pill">
          {g}
        </span>
      )),
    });
  groups.push({ key: "t", node: <span>TMDB {card.tmdbRating.toFixed(1)}</span> });

  return (
    <>
      <div className="kicker">
        {mode === "tonight" ? "Tonight's pick" : "From your backlog"}
        {position.index >= 0 && position.of > 0 && ` · ${position.index + 1} of ${position.of}`}
      </div>
      <h1>{card.title}</h1>
      {card.tagline && <div className="tagline">{card.tagline}</div>}
      <div className="facts">
        {groups.map((g, i) => (
          <Fragment key={g.key}>
            {i > 0 && <span className="sep" />}
            {g.node}
          </Fragment>
        ))}
      </div>
      {card.overview && <p className="overview">{card.overview}</p>}
      {(card.director || card.cast.length > 0) && (
        <div className="credits">
          {card.director && (
            <div>
              {card.director.includes(" & ") ? "Directors" : "Director"}
              <b>{card.director}</b>
            </div>
          )}
          {card.cast.length > 0 && (
            <div>
              Starring<b>{card.cast.slice(0, 3).join(", ")}</b>
            </div>
          )}
        </div>
      )}
      <div className="whybox">
        <div className="whyl">
          <small>Predicted for you</small>
          <div className="bignum">
            {card.predicted.toFixed(1)}
            <span>★</span>
          </div>
          <WhyRows card={card} />
        </div>
        <div className="whyr">
          {namespaces.length === 0 ? (
            <div className="nsempty">Nothing in your ratings moves this one either way yet, so it's the audience's {stars(card.crowd)}.</div>
          ) : (
            namespaces.map((ns) => <NamespaceRow key={ns.namespace} ns={ns} />)
          )}
        </div>
      </div>
    </>
  );
}
