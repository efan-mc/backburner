import type { Jobs } from "../types";

const CELLS = 30;

/** Which of the 30 cells are lit, and which of those stand for "no match". Pure, for testing. */
export function gridCells(jobs: Jobs | null): ("got" | "x" | "wait")[] {
  if (!jobs || jobs.total <= 0) return Array<"wait">(CELLS).fill("wait");
  const processed = jobs.matched + jobs.failed;
  const lit = jobs.done ? CELLS : Math.min(CELLS, Math.floor((processed / jobs.total) * CELLS));
  const xCount = jobs.failed > 0 ? Math.min(lit, Math.max(1, Math.round((jobs.failed / jobs.total) * CELLS))) : 0;
  const xAt = new Set<number>();
  for (let k = 0; k < xCount; k++) xAt.add(Math.min(lit - 1, Math.floor(((k + 0.5) * lit) / xCount)));
  return Array.from({ length: CELLS }, (_, i) => (i >= lit ? "wait" : xAt.has(i) ? "x" : "got"));
}
