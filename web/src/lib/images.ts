const TMDB = "https://image.tmdb.org/t/p";

export const posterUrl = (path: string | null, size = "w500") => (path ? `${TMDB}/${size}${path}` : null);
export const backdropUrl = (path: string | null) => (path ? `${TMDB}/w1280${path}` : null);

/** Three stable colours for a film, derived from its id, in the prototype's palette shape. */
export function palette(seed: number): [string, string, string] {
  let h = seed | 0;
  h = Math.imul(h ^ (h >>> 16), 0x45d9f3b);
  h = Math.imul(h ^ (h >>> 16), 0x45d9f3b);
  h ^= h >>> 16;
  const hue = Math.abs(h) % 360;
  const sat = 30 + (Math.abs(h >> 9) % 18);
  return [`hsl(${hue} ${sat}% 52%)`, `hsl(${hue} ${sat - 6}% 24%)`, `hsl(${hue} ${sat}% 7%)`];
}

export function posterBg(seed: number): string {
  const [a, b, c] = palette(seed);
  return `radial-gradient(120% 70% at 70% 20%, ${a} 0%, transparent 55%), radial-gradient(80% 60% at 10% 40%, ${c} 0%, transparent 70%), linear-gradient(165deg, ${b}, ${c} 60%, #0a0705)`;
}

export function backdropBg(seed: number, path: string | null = null): string {
  const [a, b, c] = palette(seed);
  const soft = a.replace(")", " / 0.53)");
  const gradient = `radial-gradient(60% 70% at 72% 35%, ${soft}, transparent 60%), radial-gradient(50% 60% at 45% 20%, ${b}, transparent 70%), linear-gradient(120deg, ${c}, ${b} 55%, ${c})`;
  const url = backdropUrl(path);
  return url ? `url("${url}") center 30% / cover no-repeat, ${gradient}` : gradient;
}
