/** "+0.4", "−0.1" (true minus sign), "0.0". */
export function signed(v: number): string {
  const r = Math.round(v * 10) / 10;
  if (r > 0) return `+${r.toFixed(1)}`;
  if (r < 0) return `−${Math.abs(r).toFixed(1)}`;
  return "0.0";
}

export const tone = (v: number): "pos" | "neg" => (v < 0 ? "neg" : "pos");

export const stars = (v: number): string => `${v.toFixed(1)}★`;

export function runtime(minutes: number | null): string | null {
  if (minutes == null || minutes <= 0) return null;
  return `${Math.floor(minutes / 60)}h ${String(minutes % 60).padStart(2, "0")}m`;
}

export function clock(d: Date): string {
  return `${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`;
}

/** Bar geometry for a centre-line track: positive grows right from 50%, negative grows left. */
export function barStyle(v: number): { left: string; width: string } {
  const w = Math.min(48, Math.abs(v) * 100);
  return v >= 0 ? { left: "50%", width: `${w}%` } : { left: `${50 - w}%`, width: `${w}%` };
}

export function addedAgo(dateAdded: string, now: Date = new Date()): string | null {
  const t = Date.parse(dateAdded);
  if (Number.isNaN(t)) return null;
  const days = Math.floor((now.getTime() - t) / 86_400_000);
  const years = Math.floor(days / 365.25);
  if (years >= 2) return `Added ${years} years ago`;
  if (years === 1) return "Added a year ago";
  const months = Math.floor(days / 30.4);
  if (months >= 2) return `Added ${months} months ago`;
  return "Added recently";
}

/** How long a film has sat on the list: "12 days", "5m", "2y", "2y 3m". */
export function onListFor(dateAdded: string, now: number = Date.now()): string | null {
  const t = Date.parse(dateAdded);
  if (Number.isNaN(t)) return null;
  const days = Math.max(0, Math.floor((now - t) / 86_400_000));
  if (days < 30) return days === 1 ? "1 day" : `${days} days`;
  const months = Math.floor(days / 30.44);
  const y = Math.floor(months / 12);
  const m = months % 12;
  if (y === 0) return `${m}m`;
  return m === 0 ? `${y}y` : `${y}y ${m}m`;
}

export const ratingStars = (r: number): string => `\u2605${r.toFixed(1)}`;

/** "neo-noir" -> "Neo-noir". Names already capitalised are unchanged */
export const capitalise = (tag: string): string => (tag ? tag.charAt(0).toUpperCase() + tag.slice(1) : tag);

export const NAMESPACE_LABEL = { KEYWORD: "Keywords", DIRECTOR: "Director", GENRE: "Genre" } as const;
export const NAMESPACE_ORDER = ["KEYWORD", "DIRECTOR", "GENRE"] as const;
