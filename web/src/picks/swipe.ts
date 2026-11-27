export type SwipeDir = "no" | "yes" | "seen";

/** Distance in px a drag must pass to count as a swipe. */
export const THRESHOLD = 110;

export function swipeDir(dx: number, dy: number): SwipeDir {
  if (dy < -THRESHOLD * 0.6 && Math.abs(dy) > Math.abs(dx)) return "seen";
  return dx > 0 ? "yes" : "no";
}

export function swipeProgress(dx: number, dy: number): number {
  const d = swipeDir(dx, dy);
  return Math.min(1, Math.max(Math.abs(dx), d === "seen" ? -dy : 0) / THRESHOLD);
}
