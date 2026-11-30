import { animate, motion, useMotionValue, useMotionValueEvent, useSpring, useTransform } from "motion/react";
import { useEffect, useImperativeHandle, useRef, type KeyboardEvent, type PointerEvent, type Ref } from "react";
import type { Card, Mode } from "../types";
import { FilmCard } from "./FilmCard";
import { swipeDir, swipeProgress, THRESHOLD, type SwipeDir } from "../picks/swipe";

export type { SwipeDir };

const DEPTH_STYLE = [
  { y: 0, scale: 1, opacity: 1 },
  { y: 12, scale: 0.95, opacity: 0.6 },
  { y: 24, scale: 0.9, opacity: 0.3 },
];

export interface StackControl {
  go: (dir: SwipeDir) => void;
}

interface StackProps {
  cards: Card[];
  mode: Mode;
  flippedId: number | null;
  topPickId: number | null;
  reducedMotion: boolean;
  control: Ref<StackControl>;
  onFlip: () => void;
  onHot: (dir: SwipeDir | null) => void;
  /** Runs before the card leaves; resolve false to keep it (e.g. a 403 on "seen"). */
  confirm: (card: Card, dir: SwipeDir) => Promise<boolean>;
  onDone: (card: Card, dir: SwipeDir) => void;
}

export function CardStack({ cards, ...rest }: StackProps) {
  const shown = cards.slice(0, 3);
  return (
    <>
      {shown
        .map((card, depth) => ({ card, depth }))
        .reverse()
        .map(({ card, depth }) => (
          <motion.div
            key={card.tmdbId}
            className="card-depth"
            style={{ position: "absolute", inset: 0, zIndex: 10 - depth }}
            initial={false}
            animate={DEPTH_STYLE[depth]}
            transition={{ duration: rest.reducedMotion ? 0 : 0.35, ease: [0.2, 0.8, 0.2, 1] }}
          >
            {depth === 0 ? (
              <TopCard card={card} {...rest} />
            ) : (
              <div className="card" aria-hidden="true">
                <FilmCard card={card} mode={rest.mode} flipped={false} />
              </div>
            )}
          </motion.div>
        ))}
    </>
  );
}

const FORCED = { none: 0, no: 1, yes: 2, seen: 3 } as const;

const TILT_SPRING = { stiffness: 260, damping: 22 };

/** Stamp opacity from the drag offset, or fully on when a button or key forced that direction. */
function stampOpacity(which: SwipeDir) {
  return ([dx = 0, dy = 0, f = FORCED.none]: number[]) => {
    if (f === FORCED[which]) return 1;
    if (f !== FORCED.none) return 0;
    return swipeDir(dx, dy) === which ? swipeProgress(dx, dy) : 0;
  };
}

function TopCard({
  card,
  mode,
  flippedId,
  topPickId,
  reducedMotion,
  control,
  onFlip,
  onHot,
  confirm,
  onDone,
}: Omit<StackProps, "cards"> & { card: Card }) {
  const x = useMotionValue(0);
  const y = useMotionValue(0);
  const opacity = useMotionValue(1);
  const forced = useMotionValue<number>(FORCED.none);
  const rotate = useTransform(x, (v) => Math.max(-30, Math.min(30, v * 0.06)));
  const stamps = {
    no: useTransform([x, y, forced], stampOpacity("no")),
    yes: useTransform([x, y, forced], stampOpacity("yes")),
    seen: useTransform([x, y, forced], stampOpacity("seen")),
  };

  const dragged = useRef(false);
  const busy = useRef(false);
  const touched = useRef(false);

  // Tilt and sheen follow a mouse (not touch), and never while dragging.
  // useSpring retargets once per frame; starting a new spring on every pointermove carried
  // Firefox's event timing into the velocity and the tilt grew without bound
  const tiltX = useSpring(0, TILT_SPRING);
  const tiltY = useSpring(0, TILT_SPRING);
  const sheenX = useMotionValue(50);
  const sheenY = useMotionValue(30);
  const sheen = useTransform([sheenX, sheenY], ([sx, sy]: number[]) =>
    `radial-gradient(circle at ${sx}% ${sy}%, rgba(255, 240, 215, 0.06), transparent 45%)`);
  const sheenOpacity = useMotionValue(0);
  const onPointerMove = (e: PointerEvent<HTMLDivElement>) => {
    if (reducedMotion || e.pointerType !== "mouse" || e.buttons !== 0 || busy.current) return;
    const r = e.currentTarget.getBoundingClientRect();
    const px = (e.clientX - r.left) / r.width;
    const py = (e.clientY - r.top) / r.height;
    // Up to 3 degrees each way, enough to feel it without the card swimming
    tiltY.set((px - 0.5) * 6);
    tiltX.set((0.5 - py) * 6);
    sheenX.set(px * 100);
    sheenY.set(py * 100);
    void animate(sheenOpacity, 1, { duration: 0.2 });
  };
  const untilt = () => {
    tiltX.set(0);
    tiltY.set(0);
    void animate(sheenOpacity, 0, { duration: 0.3 });
  };

  // First card of the session nudges left and right once if nobody has touched it
  useEffect(() => {
    if (reducedMotion || topPickId !== card.tmdbId) return;
    let hinted = false;
    try {
      hinted = sessionStorage.getItem("tr:hinted") === "1";
    } catch {
      // Private mode, just hint
    }
    if (hinted) return;
    const timer = setTimeout(() => {
      if (touched.current || busy.current) return;
      try {
        sessionStorage.setItem("tr:hinted", "1");
      } catch {
        // Fine, it may hint again
      }
      void animate(x, [0, -22, 16, -6, 0], { duration: 1, ease: "easeInOut" });
    }, 2000);
    return () => clearTimeout(timer);
  }, [card.tmdbId, topPickId, reducedMotion, x]);
  const hot = useRef<SwipeDir | null>(null);

  const setHot = (d: SwipeDir | null) => {
    if (hot.current === d) return;
    hot.current = d;
    onHot(d);
  };
  const paint = () => {
    if (forced.get() !== FORCED.none) return;
    const dx = x.get();
    const dy = y.get();
    setHot(swipeProgress(dx, dy) > 0.35 ? swipeDir(dx, dy) : null);
  };
  useMotionValueEvent(x, "change", paint);
  useMotionValueEvent(y, "change", paint);

  const springBack = () => {
    forced.set(FORCED.none);
    setHot(null);
    const spring = { type: "spring", stiffness: 420, damping: 26 } as const;
    void animate(x, 0, spring);
    void animate(y, 0, spring);
  };

  const fling = async (dir: SwipeDir) => {
    if (reducedMotion) {
      await animate(opacity, 0, { duration: 0.22 });
      return;
    }
    const w = window.innerWidth;
    const ease = { duration: 0.42, ease: [0.4, 0, 0.6, 1] } as const;
    const moves =
      dir === "seen"
        ? [animate(y, -window.innerHeight * 1.2, ease), animate(x, x.get() * 0.3, ease)]
        : [animate(x, dir === "yes" ? w : -w, ease), animate(y, y.get() + 40, ease)];
    void animate(opacity, 0, ease);
    await Promise.all(moves);
  };

  const commit = async (dir: SwipeDir, fromButton: boolean) => {
    if (busy.current) return;
    busy.current = true;
    if (fromButton) {
      forced.set(FORCED[dir]);
      hot.current = dir;
      onHot(dir);
    }
    const ok = await confirm(card, dir);
    if (!ok) {
      busy.current = false;
      springBack();
      return;
    }
    forced.set(FORCED[dir]);
    await fling(dir);
    setHot(null);
    onDone(card, dir);
  };

  useImperativeHandle(control, () => ({ go: (dir) => void commit(dir, true) }));

  const onDragEnd = () => {
    const dx = x.get();
    const dy = y.get();
    const d = swipeDir(dx, dy);
    const past = d === "seen" ? -dy > THRESHOLD : Math.abs(dx) > THRESHOLD;
    if (past) void commit(d, false);
    else springBack();
  };

  const flipped = flippedId === card.tmdbId;
  const onKeyDown = (e: KeyboardEvent) => {
    if (e.key === "Enter") {
      e.preventDefault();
      onFlip();
    }
  };

  return (
    <motion.div
      className={`card top${flipped ? " flipped" : ""}`}
      style={{ x, y, rotate, opacity }}
      drag
      dragMomentum={false}
      dragElastic={1}
      onPointerDown={() => {
        dragged.current = false;
        touched.current = true;
      }}
      onPointerMove={onPointerMove}
      onPointerLeave={untilt}
      onDragStart={() => {
        dragged.current = true;
        untilt();
      }}
      onDragEnd={onDragEnd}
      onClick={() => {
        if (!dragged.current && !busy.current) onFlip();
      }}
      onKeyDown={onKeyDown}
      role="button"
      tabIndex={0}
      aria-label={`${card.title}. ${flipped ? "Showing why it was picked" : "Showing the poster"}. Press Enter to flip.`}
      data-testid="top-card"
    >
      <motion.div className="tilt" style={{ rotateX: tiltX, rotateY: tiltY, transformPerspective: 900 }}>
        <FilmCard
          card={card}
          mode={mode}
          flipped={flipped}
          topPick={topPickId === card.tmdbId}
          stamps={stamps}
          countUp
        />
        <motion.div className="sheen" aria-hidden="true" style={{ background: sheen, opacity: sheenOpacity }} />
      </motion.div>
    </motion.div>
  );
}
