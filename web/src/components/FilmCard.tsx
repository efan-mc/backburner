import { motion, useAnimate, type MotionValue } from "motion/react";
import { useEffect, useRef, useState } from "react";
import { useReducedMotion } from "../lib/useReducedMotion";
import { addedAgo, capitalise, runtime } from "../lib/format";
import { orderedNamespaces } from "../picks/explain";
import type { Card, Mode } from "../types";
import { BecauseLine, BecauseYouRated } from "./BecauseYouRated";
import { Poster } from "./Poster";
import { ScoreStrip } from "./ScoreStrip";
import { CrowdSentence, NamespaceBar, SumLine } from "./WhyParts";

export interface StampOpacity {
  no: MotionValue<number>;
  yes: MotionValue<number>;
  seen: MotionValue<number>;
}

interface Props {
  card: Card;
  mode: Mode;
  flipped: boolean;
  topPick?: boolean;
  stamps?: StampOpacity;
  countUp?: boolean;
}

export function FilmCardFront({ card, mode, topPick, stamps, countUp, hidden }: Omit<Props, "flipped"> & { hidden?: boolean }) {
  const length = runtime(card.runtimeMinutes);
  const mark = mode === "backlog" ? addedAgo(card.dateAdded) : card.director ? `A ${card.director} film` : null;
  const meta = [card.year != null ? String(card.year) : null, length, card.director].filter(
    (x): x is string => x != null,
  );
  return (
    <div className="face front" aria-hidden={hidden || undefined}>
      <Poster tmdbId={card.tmdbId} posterPath={card.posterPath} />
      <div className="grain" />
      {mark && <div className="pmark">{mark}</div>}
      {topPick && <div className="badge">Top pick</div>}
      <div className="tap" aria-hidden="true">
        Tap for why
      </div>
      <div className="shade" />
      <motion.div className="stamp no" style={{ opacity: stamps?.no ?? 0 }} aria-hidden="true">
        NOT TONIGHT
      </motion.div>
      <motion.div className="stamp yes" style={{ opacity: stamps?.yes ?? 0 }} aria-hidden="true">
        WATCHING
      </motion.div>
      <motion.div className="stamp seen" style={{ opacity: stamps?.seen ?? 0 }} aria-hidden="true">
        SEEN IT
      </motion.div>
      <div className="info">
        <h2 className="ctitle">{card.title}</h2>
        <div className="meta">
          {meta.flatMap((m, i) => [
            ...(i > 0 ? [<span key={`sep${i}`} className="sep" />] : []),
            <span key={`m${i}`}>{m}</span>,
          ])}
        </div>
        <ScoreStrip predicted={card.predicted} crowd={card.crowd} taste={card.taste} countUp={countUp} />
        {card.topTags.length > 0 && (
          <div className="tags">
            {card.topTags.slice(0, 3).map((t) => (
              <span key={t} className="tag">
                {capitalise(t)}
              </span>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

export function FilmCardBack({ card, hidden }: { card: Card; hidden?: boolean }) {
  const namespaces = orderedNamespaces(card);
  return (
    <div className="face back" aria-hidden={hidden || undefined} data-testid="card-back">
      <div className="backbody back-phone">
        <h2>
          {card.title}
          {card.year != null && <span className="yr">{card.year}</span>}
        </h2>
        <p className="lead">
          <CrowdSentence card={card} />
        </p>
        <SumLine card={card} />
        {namespaces.length === 0 ? (
          <p className="why" style={{ marginTop: 12 }}>
            Nothing in your ratings moves this one either way yet.
          </p>
        ) : (
          namespaces.map((ns) => <NamespaceBar key={ns.namespace} ns={ns} />)
        )}
      </div>
      <BecauseLine card={card} />
      <BecauseYouRated card={card} />
      <div className="foot">
        <span className="back-phone">Centre line = the audience</span>
        <span className="ml-auto">Tap to flip</span>
      </div>
    </div>
  );
}

/**
 * Both faces with a two-half flip: turn to 90°, swap which face shows, jump to −90°, turn back to 0°.
 * Neither face is ever rotated itself, so there's no reliance on preserve-3d / backface-visibility
 * (Firefox flattens those and showed mirrored faces). `flipped` is the target; `showBack` is what's on screen.
 */
export function FilmCard({ card, mode, flipped, topPick, stamps, countUp }: Props) {
  const reduced = useReducedMotion();
  const [scope, animate] = useAnimate<HTMLDivElement>();
  const [showBack, setShowBack] = useState(flipped);
  const shownRef = useRef(flipped);

  useEffect(() => {
    const el = scope.current;
    if (!el) return;
    let cancelled = false;
    const swap = () => {
      shownRef.current = flipped;
      setShowBack(flipped);
    };
    void (async () => {
      if (shownRef.current === flipped) {
        // Already on the right face (e.g. a double tap landed mid-turn): just settle flat.
        await animate(el, reduced ? { opacity: 1, rotateY: 0 } : { rotateY: 0, opacity: 1 }, { duration: 0.2, ease: "easeOut" });
        return;
      }
      if (reduced) {
        await animate(el, { opacity: 0 }, { duration: 0.1 });
        if (cancelled) return;
        swap();
        await animate(el, { opacity: 1 }, { duration: 0.12 });
        return;
      }
      await animate(el, { rotateY: 90 }, { duration: 0.22, ease: "easeIn" });
      if (cancelled) return;
      swap();
      await animate(el, { rotateY: -90 }, { duration: 0 });
      if (cancelled) return;
      await animate(el, { rotateY: 0 }, { duration: 0.28, ease: "easeOut" });
    })();
    return () => {
      cancelled = true;
    };
  }, [flipped, reduced, animate, scope]);

  return (
    <div className="inner" ref={scope} data-face={showBack ? "back" : "front"}>
      <FilmCardFront card={card} mode={mode} topPick={topPick} stamps={stamps} countUp={countUp} hidden={showBack} />
      <FilmCardBack card={card} hidden={!showBack} />
    </div>
  );
}
