import type { Card, Mode, Signal } from "../types";

export type Verdict = "pass" | "seen" | "watch";
export type Status = "loading" | "ready" | "error";

export interface ModeState {
  /** Films the server should leave out of the next deal for this mode. */
  excludes: number[];
  /** Every card dealt in this round, in display order (fresh deal + prefetched batches). */
  dealt: Card[];
  /** tmdbId -> which batch it arrived in (0 = the fresh deal), for the progress dashes. */
  batchOf: Record<number, number>;
  /** tmdbIds still to decide on, top card first. */
  queue: number[];
  verdicts: Record<number, Verdict>;
  signal: Signal | null;
  status: Status;
  /** False once a prefetch brought nothing new: the pool is used up. */
  more: boolean;
  prefetching: boolean;
  /** Top-ups that failed in a row. A failure isn't the pool running out, so it's retried up to PREFETCH_ATTEMPTS. */
  prefetchFailures: number;
  /** Bumped on every fresh deal so a late response for an old deal is ignored. */
  dealId: number;
}

export interface PicksState {
  mode: Mode;
  modes: Record<Mode, ModeState>;
  watching: Card | null;
}

export type PicksAction =
  | { type: "setMode"; mode: Mode }
  | { type: "requestDeal" }
  | { type: "deal"; mode: Mode; dealId: number; signal: Signal; cards: Card[] }
  | { type: "dealFailed"; mode: Mode; dealId: number }
  | { type: "prefetchStart"; mode: Mode }
  | { type: "prefetched"; mode: Mode; dealId: number; signal: Signal; cards: Card[] }
  | { type: "prefetchFailed"; mode: Mode; dealId: number }
  | { type: "pass"; tmdbId: number }
  | { type: "seen"; tmdbId: number }
  | { type: "watch"; tmdbId: number }
  | { type: "restore" }
  | { type: "redeal" };

export function emptyMode(): ModeState {
  return {
    excludes: [],
    dealt: [],
    batchOf: {},
    queue: [],
    verdicts: {},
    signal: null,
    status: "loading",
    more: true,
    prefetching: false,
    prefetchFailures: 0,
    dealId: 0,
  };
}

export function initialPicks(mode: Mode = "tonight"): PicksState {
  return { mode, modes: { tonight: emptyMode(), backlog: emptyMode() }, watching: null };
}

const addUnique = (xs: readonly number[], x: number) => (xs.includes(x) ? [...xs] : [...xs, x]);
const unique = (xs: readonly number[]) => [...new Set(xs)];

/** A fresh round for this mode: excludes are kept, everything else resets. */
function freshRound(ms: ModeState, keepExcludes: boolean): ModeState {
  return { ...emptyMode(), excludes: keepExcludes ? ms.excludes : [], dealId: ms.dealId + 1 };
}

function updateMode(state: PicksState, mode: Mode, fn: (ms: ModeState) => ModeState): PicksState {
  return { ...state, modes: { ...state.modes, [mode]: fn(state.modes[mode]) } };
}

function decide(ms: ModeState, tmdbId: number, verdict: Verdict, exclude: boolean): ModeState {
  if (!ms.queue.includes(tmdbId)) return ms;
  return {
    ...ms,
    queue: ms.queue.filter((id) => id !== tmdbId),
    excludes: exclude ? addUnique(ms.excludes, tmdbId) : ms.excludes,
    verdicts: { ...ms.verdicts, [tmdbId]: verdict },
  };
}

export function picksReducer(state: PicksState, action: PicksAction): PicksState {
  switch (action.type) {
    case "setMode": {
      if (action.mode === state.mode) return state;
      const next = updateMode(state, action.mode, (ms) => freshRound(ms, true));
      return { ...next, mode: action.mode, watching: null };
    }
    case "requestDeal":
      return updateMode(state, state.mode, (ms) => freshRound(ms, true));
    case "deal":
      return updateMode(state, action.mode, (ms) => {
        if (action.dealId !== ms.dealId) return ms;
        const cards = dedupe(action.cards, new Set(ms.excludes));
        return {
          ...ms,
          dealt: cards,
          batchOf: Object.fromEntries(cards.map((c) => [c.tmdbId, 0])),
          queue: cards.map((c) => c.tmdbId),
          verdicts: {},
          signal: action.signal,
          status: "ready",
          more: cards.length > 0,
          prefetching: false,
        };
      });
    case "dealFailed":
      return updateMode(state, action.mode, (ms) =>
        action.dealId === ms.dealId ? { ...ms, status: "error", prefetching: false } : ms,
      );
    case "prefetchStart":
      return updateMode(state, action.mode, (ms) => ({ ...ms, prefetching: true }));
    case "prefetched":
      return updateMode(state, action.mode, (ms) => {
        if (action.dealId !== ms.dealId) return ms;
        const seenIds = new Set([...ms.dealt.map((c) => c.tmdbId), ...ms.excludes]);
        const fresh = dedupe(action.cards, seenIds);
        const batch = Math.max(-1, ...Object.values(ms.batchOf)) + 1;
        return {
          ...ms,
          dealt: [...ms.dealt, ...fresh],
          batchOf: { ...ms.batchOf, ...Object.fromEntries(fresh.map((c) => [c.tmdbId, batch])) },
          queue: [...ms.queue, ...fresh.map((c) => c.tmdbId)],
          signal: action.signal,
          more: fresh.length > 0,
          prefetching: false,
          prefetchFailures: 0,
        };
      });
    case "prefetchFailed":
      return updateMode(state, action.mode, (ms) =>
        action.dealId === ms.dealId
          ? { ...ms, prefetching: false, prefetchFailures: ms.prefetchFailures + 1 }
          : ms,
      );
    case "pass":
      return updateMode(state, state.mode, (ms) => decide(ms, action.tmdbId, "pass", true));
    case "seen": {
      // Seen films leave both pools, not just the one on screen.
      const current = decide(state.modes[state.mode], action.tmdbId, "seen", true);
      if (current === state.modes[state.mode]) return state;
      const other: Mode = state.mode === "tonight" ? "backlog" : "tonight";
      const om = state.modes[other];
      return {
        ...state,
        modes: {
          ...state.modes,
          [state.mode]: current,
          [other]: {
            ...om,
            excludes: addUnique(om.excludes, action.tmdbId),
            queue: om.queue.filter((id) => id !== action.tmdbId),
          },
        },
      };
    }
    case "watch": {
      const ms = state.modes[state.mode];
      const card = ms.dealt.find((c) => c.tmdbId === action.tmdbId);
      if (!card || !ms.queue.includes(card.tmdbId)) return state;
      const next = updateMode(state, state.mode, (m) => decide(m, action.tmdbId, "watch", false));
      return { ...next, watching: card };
    }
    case "restore": {
      const card = state.watching;
      if (!card) return state;
      const next = updateMode(state, state.mode, (ms) => {
        const verdicts = Object.fromEntries(
          Object.entries(ms.verdicts).filter(([id]) => Number(id) !== card.tmdbId),
        ) as Record<number, Verdict>;
        const known = ms.dealt.some((c) => c.tmdbId === card.tmdbId);
        return {
          ...ms,
          dealt: known ? ms.dealt : [card, ...ms.dealt],
          batchOf: known ? ms.batchOf : { ...ms.batchOf, [card.tmdbId]: 0 },
          queue: [card.tmdbId, ...ms.queue.filter((id) => id !== card.tmdbId)],
          verdicts,
        };
      });
      return { ...next, watching: null };
    }
    case "redeal":
      return { ...updateMode(state, state.mode, (ms) => freshRound(ms, false)), watching: null };
  }
}

function dedupe(cards: readonly Card[], skip: Set<number>): Card[] {
  const out: Card[] = [];
  for (const c of cards) {
    if (skip.has(c.tmdbId)) continue;
    skip.add(c.tmdbId);
    out.push(c);
  }
  return out;
}

// ---------- selectors ----------

export const currentMode = (s: PicksState): ModeState => s.modes[s.mode];

export function cardById(ms: ModeState, tmdbId: number): Card | undefined {
  return ms.dealt.find((c) => c.tmdbId === tmdbId);
}

export function queueCards(ms: ModeState): Card[] {
  return ms.queue.map((id) => cardById(ms, id)).filter((c): c is Card => c !== undefined);
}

export const PREFETCH_BELOW = 2;
export const PREFETCH_ATTEMPTS = 3;

export function needsPrefetch(ms: ModeState): boolean {
  return (
    ms.status === "ready" &&
    ms.more &&
    !ms.prefetching &&
    ms.prefetchFailures < PREFETCH_ATTEMPTS &&
    ms.queue.length < PREFETCH_BELOW
  );
}

/** Out of cards because the top-ups kept failing, not because the pool ran out. */
export function prefetchStalled(ms: ModeState): boolean {
  return (
    ms.status === "ready" &&
    ms.queue.length === 0 &&
    ms.more &&
    !ms.prefetching &&
    ms.prefetchFailures >= PREFETCH_ATTEMPTS
  );
}

/** What the server should leave out when topping up: excluded films plus everything already dealt. */
export function prefetchExclude(ms: ModeState): number[] {
  return unique([...ms.excludes, ...ms.dealt.map((c) => c.tmdbId)]);
}

export function isExhausted(ms: ModeState): boolean {
  return ms.status === "ready" && ms.queue.length === 0 && !ms.prefetching && !ms.more;
}

/** The batch the top card belongs to, as the progress dashes and "n of m" count show it. */
export function currentBatch(ms: ModeState): { cards: Card[]; index: number } {
  const top = ms.queue[0];
  const lastBatch = Math.max(0, ...Object.values(ms.batchOf));
  const batch = top !== undefined ? (ms.batchOf[top] ?? 0) : lastBatch;
  const cards = ms.dealt.filter((c) => (ms.batchOf[c.tmdbId] ?? 0) === batch);
  return { cards, index: top === undefined ? -1 : cards.findIndex((c) => c.tmdbId === top) };
}
