import type { Card } from "../types";
import type { Verdict } from "./reducer";

/** The rest of the round around the top card: up to 3 recent decisions, then what's coming. */
export function upNextWindow(dealt: Card[], topId: number | null, verdicts: Record<number, Verdict>): Card[] {
  const others = dealt.filter((c) => c.tmdbId !== topId);
  const decided = others.filter((c) => verdicts[c.tmdbId]).slice(-3);
  const pending = others.filter((c) => !verdicts[c.tmdbId]);
  const pick = new Set([...decided, ...pending].slice(0, 7).map((c) => c.tmdbId));
  return others.filter((c) => pick.has(c.tmdbId));
}
