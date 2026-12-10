import { describe, expect, it } from "vitest";
import { cards, makeCard } from "../test/cards";
import {
  currentBatch,
  currentMode,
  initialPicks,
  isExhausted,
  needsPrefetch,
  picksReducer,
  prefetchExclude,
  prefetchStalled,
  queueCards,
  type PicksAction,
  type PicksState,
} from "./reducer";

const run = (state: PicksState, ...actions: PicksAction[]) => actions.reduce(picksReducer, state);

/** A state with tonight dealt [1..n]. */
function dealt(n = 4): PicksState {
  const s = initialPicks();
  return picksReducer(s, {
    type: "deal",
    mode: "tonight",
    dealId: 0,
    signal: "NORMAL",
    cards: cards(...Array.from({ length: n }, (_, i) => i + 1)),
  });
}

describe("deal", () => {
  it("fills the queue in display order and marks the mode ready", () => {
    const s = dealt(3);
    expect(s.modes.tonight.queue).toEqual([1, 2, 3]);
    expect(s.modes.tonight.status).toBe("ready");
    expect(s.modes.tonight.signal).toBe("NORMAL");
  });

  it("ignores a response for an older deal", () => {
    const s = run(initialPicks(), { type: "requestDeal" });
    const stale = picksReducer(s, { type: "deal", mode: "tonight", dealId: 0, signal: "NORMAL", cards: cards(9) });
    expect(stale.modes.tonight.queue).toEqual([]);
    expect(stale.modes.tonight.status).toBe("loading");
  });

  it("drops duplicate ids within one response", () => {
    const s = picksReducer(initialPicks(), {
      type: "deal",
      mode: "tonight",
      dealId: 0,
      signal: "NORMAL",
      cards: [makeCard(1), makeCard(2), makeCard(1)],
    });
    expect(s.modes.tonight.queue).toEqual([1, 2]);
  });
});

describe("pass", () => {
  it("removes the card and adds it to this mode's excludes only", () => {
    const s = run(dealt(), { type: "pass", tmdbId: 1 });
    expect(s.modes.tonight.queue).toEqual([2, 3, 4]);
    expect(s.modes.tonight.excludes).toEqual([1]);
    expect(s.modes.tonight.verdicts[1]).toBe("pass");
    expect(s.modes.backlog.excludes).toEqual([]);
  });

  it("keeps excludes per mode across a mode switch and back", () => {
    let s = run(dealt(), { type: "pass", tmdbId: 1 }, { type: "setMode", mode: "backlog" });
    expect(s.mode).toBe("backlog");
    s = run(
      s,
      { type: "deal", mode: "backlog", dealId: s.modes.backlog.dealId, signal: "NORMAL", cards: cards(20, 21) },
      { type: "pass", tmdbId: 20 },
    );
    expect(s.modes.backlog.excludes).toEqual([20]);
    s = picksReducer(s, { type: "setMode", mode: "tonight" });
    expect(s.modes.tonight.excludes).toEqual([1]);
    expect(s.modes.tonight.status).toBe("loading");
    expect(s.modes.backlog.excludes).toEqual([20]);
  });

  it("is a no-op for a card that isn't in the queue", () => {
    const s = dealt();
    expect(picksReducer(s, { type: "pass", tmdbId: 99 })).toEqual(s);
  });
});

describe("seen", () => {
  it("removes the card, records the verdict and excludes it from both modes", () => {
    const s = run(dealt(), { type: "seen", tmdbId: 2 });
    expect(s.modes.tonight.queue).toEqual([1, 3, 4]);
    expect(s.modes.tonight.verdicts[2]).toBe("seen");
    expect(s.modes.tonight.excludes).toContain(2);
    expect(s.modes.backlog.excludes).toContain(2);
  });
});

describe("watch then restore", () => {
  it("moves the card to watching, then puts it back on top", () => {
    let s = run(dealt(), { type: "pass", tmdbId: 1 }, { type: "watch", tmdbId: 3 });
    expect(s.watching?.tmdbId).toBe(3);
    expect(s.modes.tonight.queue).toEqual([2, 4]);
    expect(s.modes.tonight.excludes).toEqual([1]);
    s = picksReducer(s, { type: "restore" });
    expect(s.watching).toBeNull();
    expect(s.modes.tonight.queue).toEqual([3, 2, 4]);
    expect(s.modes.tonight.verdicts[3]).toBeUndefined();
    expect(s.modes.tonight.verdicts[1]).toBe("pass");
  });

  it("restore without watching does nothing", () => {
    const s = dealt();
    expect(picksReducer(s, { type: "restore" })).toBe(s);
  });
});

describe("redeal", () => {
  it("clears this mode's excludes and round, but not the other mode's", () => {
    let s = run(dealt(), { type: "pass", tmdbId: 1 }, { type: "setMode", mode: "backlog" });
    s = run(
      s,
      { type: "deal", mode: "backlog", dealId: s.modes.backlog.dealId, signal: "NORMAL", cards: cards(20) },
      { type: "pass", tmdbId: 20 },
    );
    const before = s.modes.backlog.dealId;
    s = picksReducer(s, { type: "redeal" });
    expect(s.modes.backlog.excludes).toEqual([]);
    expect(s.modes.backlog.dealt).toEqual([]);
    expect(s.modes.backlog.status).toBe("loading");
    expect(s.modes.backlog.dealId).toBe(before + 1);
    expect(s.modes.tonight.excludes).toEqual([1]);
  });
});

describe("prefetch", () => {
  it("asks for more once fewer than two cards remain", () => {
    let s = dealt(3);
    expect(needsPrefetch(currentMode(s))).toBe(false);
    s = run(s, { type: "pass", tmdbId: 1 }, { type: "pass", tmdbId: 2 });
    expect(needsPrefetch(currentMode(s))).toBe(true);
    expect(prefetchExclude(currentMode(s))).toEqual([1, 2, 3]);
    s = picksReducer(s, { type: "prefetchStart", mode: "tonight" });
    expect(needsPrefetch(currentMode(s))).toBe(false);
  });

  it("de-duplicates against every card already dealt and excluded", () => {
    let s = run(dealt(3), { type: "pass", tmdbId: 1 }, { type: "pass", tmdbId: 2 }, { type: "prefetchStart", mode: "tonight" });
    s = picksReducer(s, {
      type: "prefetched",
      mode: "tonight",
      dealId: 0,
      signal: "NORMAL",
      cards: cards(1, 3, 5, 6, 5),
    });
    const ms = currentMode(s);
    expect(ms.queue).toEqual([3, 5, 6]);
    expect(ms.dealt.map((c) => c.tmdbId)).toEqual([1, 2, 3, 5, 6]);
    expect(ms.batchOf[5]).toBe(1);
    expect(ms.more).toBe(true);
    expect(queueCards(ms).map((c) => c.tmdbId)).toEqual([3, 5, 6]);
  });

  it("treats an empty top-up as the pool running out", () => {
    let s = run(dealt(1), { type: "prefetchStart", mode: "tonight" });
    s = picksReducer(s, { type: "prefetched", mode: "tonight", dealId: 0, signal: "NORMAL", cards: cards(1) });
    expect(currentMode(s).more).toBe(false);
    s = picksReducer(s, { type: "pass", tmdbId: 1 });
    expect(isExhausted(currentMode(s))).toBe(true);
    expect(needsPrefetch(currentMode(s))).toBe(false);
  });

  it("keeps the round going after a failed top-up and asks again", () => {
    let s = run(dealt(1), { type: "prefetchStart", mode: "tonight" });
    s = picksReducer(s, { type: "prefetchFailed", mode: "tonight", dealId: 0 });
    expect(needsPrefetch(currentMode(s))).toBe(true);
    s = picksReducer(s, { type: "pass", tmdbId: 1 });
    expect(isExhausted(currentMode(s))).toBe(false);
  });

  it("stops asking after three failed top-ups and reports the round as stalled, not finished", () => {
    let s = dealt(1);
    for (let i = 0; i < 3; i++) {
      s = run(s, { type: "prefetchStart", mode: "tonight" }, { type: "prefetchFailed", mode: "tonight", dealId: 0 });
    }
    expect(needsPrefetch(currentMode(s))).toBe(false);
    expect(prefetchStalled(currentMode(s))).toBe(false);
    s = picksReducer(s, { type: "pass", tmdbId: 1 });
    expect(isExhausted(currentMode(s))).toBe(false);
    expect(prefetchStalled(currentMode(s))).toBe(true);
  });

  it("a successful top-up clears earlier failures", () => {
    let s = dealt(1);
    for (let i = 0; i < 2; i++) {
      s = run(s, { type: "prefetchStart", mode: "tonight" }, { type: "prefetchFailed", mode: "tonight", dealId: 0 });
    }
    s = run(
      s,
      { type: "prefetchStart", mode: "tonight" },
      { type: "prefetched", mode: "tonight", dealId: 0, signal: "NORMAL", cards: cards(2) },
      { type: "pass", tmdbId: 1 },
      { type: "prefetchStart", mode: "tonight" },
      { type: "prefetchFailed", mode: "tonight", dealId: 0 },
    );
    expect(needsPrefetch(currentMode(s))).toBe(true);
  });

  it("ignores a top-up that arrives after a redeal", () => {
    let s = run(dealt(1), { type: "prefetchStart", mode: "tonight" }, { type: "redeal" });
    s = picksReducer(s, { type: "prefetched", mode: "tonight", dealId: 0, signal: "NORMAL", cards: cards(7) });
    expect(currentMode(s).dealt).toEqual([]);
  });
});

describe("exhausted and batches", () => {
  it("an empty first deal is exhausted, not loading", () => {
    const s = picksReducer(initialPicks(), { type: "deal", mode: "tonight", dealId: 0, signal: "NORMAL", cards: [] });
    expect(isExhausted(currentMode(s))).toBe(true);
  });

  it("reports the top card's batch for the dashes", () => {
    let s = run(dealt(2), { type: "prefetchStart", mode: "tonight" });
    s = picksReducer(s, { type: "prefetched", mode: "tonight", dealId: 0, signal: "NORMAL", cards: cards(3, 4) });
    expect(currentBatch(currentMode(s))).toMatchObject({ index: 0 });
    s = run(s, { type: "pass", tmdbId: 1 }, { type: "pass", tmdbId: 2 });
    const b = currentBatch(currentMode(s));
    expect(b.cards.map((c) => c.tmdbId)).toEqual([3, 4]);
    expect(b.index).toBe(0);
  });
});
