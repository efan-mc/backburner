import { WALL_POSTERS } from "../lib/wallPosters";
import type { Card, Jobs, Mode, PicksResponse, Signal, UploadResponse } from "../types";
import { FILMS, PROFILE } from "./data";

/**
 * Dev-only fake API, installed over window.fetch when VITE_MOCK=1. Never imported in a normal build.
 * Upload file names steer it: "bad" -> 400, "big" -> 413, "limit" -> 429, "busy" -> one 503, "cold" / "low" -> signals.
 */

export const SAMPLE_ID = "sample";
const MATCH_MS = 4000;
const TOTAL = 846;

interface MockMember {
  token: string | null;
  createdAt: number;
  signal: Signal;
  seen: Set<number>;
}

const members = new Map<string, MockMember>();
let busyServed = false;

function memberFor(id: string): MockMember | undefined {
  const known = members.get(id);
  if (known) return known;
  if (id === SAMPLE_ID) {
    const m: MockMember = { token: null, createdAt: 0, signal: "NORMAL", seen: new Set() };
    members.set(id, m);
    return m;
  }
  // Survive a page reload: ids look like mock-<createdAt>-<signal>.
  const match = /^mock-(\d+)-(NORMAL|COLD_START|LOW_SIGNAL)$/.exec(id);
  if (!match) return undefined;
  const m: MockMember = { token: `key-${id}`, createdAt: Number(match[1]), signal: match[2] as Signal, seen: new Set() };
  members.set(id, m);
  return m;
}

const json = (body: unknown, status = 200, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json", ...headers } });

const problem = (status: number, title: string, detail: string, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify({ type: "about:blank", title, status, detail }), {
    status,
    headers: { "Content-Type": "application/problem+json", ...headers },
  });

const delay = () => new Promise((r) => setTimeout(r, 120 + Math.random() * 140));

function jobsFor(m: MockMember): Jobs {
  const frac = m.createdAt === 0 ? 1 : Math.min(1, (Date.now() - m.createdAt) / MATCH_MS);
  const failed = Math.round(frac * 18);
  const matched = Math.round(frac * (TOTAL - 18));
  return { total: TOTAL, matched, failed, pending: TOTAL - matched - failed, done: frac >= 1, posters: matched > 0 ? WALL_POSTERS.slice(0, 20) : [] };
}

function pool(mode: Mode, m: MockMember): Card[] {
  const open = FILMS.filter((f) => !m.seen.has(f.tmdbId));
  if (mode === "tonight") return open;
  return [...open].sort((a, b) => a.dateAdded.localeCompare(b.dateAdded)).slice(0, 4);
}

function shape(c: Card, signal: Signal): Card {
  if (signal !== "COLD_START") return c;
  return { ...c, taste: 0, predicted: c.crowd, namespaces: [], topTags: [], becauseYouRated: [] };
}

/** Top 24 by predicted, then Gumbel top-k at T = 0.3, as the real server deals. */
function deal(cards: Card[], film: number | null): Card[] {
  const first = film != null ? cards.find((c) => c.tmdbId === film) : undefined;
  const rest = cards
    .filter((c) => c !== first)
    .sort((a, b) => b.predicted - a.predicted)
    .slice(0, 24)
    .map((c) => ({ c, k: c.predicted / 0.3 - Math.log(-Math.log(Math.random())) }))
    .sort((a, b) => b.k - a.k)
    .map((x) => x.c);
  return (first ? [first, ...rest] : rest).slice(0, 8);
}

async function handle(url: URL, init: RequestInit | undefined): Promise<Response> {
  await delay();
  const method = (init?.method ?? "GET").toUpperCase();
  const path = url.pathname;

  if (method === "POST" && path === "/api/members") {
    const file = init?.body instanceof FormData ? init.body.get("export") : null;
    const name = file instanceof File ? file.name.toLowerCase() : "";
    if (name.includes("bad")) return problem(400, "Invalid export", "watchlist.csv is missing from the export.");
    if (name.includes("limit"))
      return problem(429, "Too Many Requests", "Too many uploads from this address, try again later.", { "Retry-After": "600" });
    if (name.includes("big")) return problem(413, "Payload too large", "Upload exceeds 20 MB.");
    if (name.includes("busy") && !busyServed) {
      busyServed = true;
      return problem(503, "Busy", "Too many uploads right now.", { "Retry-After": "2" });
    }
    const signal: Signal = name.includes("cold") ? "COLD_START" : name.includes("low") ? "LOW_SIGNAL" : "NORMAL";
    const createdAt = Date.now();
    const memberId = `mock-${createdAt}-${signal}`;
    const m = memberFor(memberId);
    if (!m) return problem(500, "Mock", "could not create member");
    const res: UploadResponse = {
      memberId,
      editToken: m.token ?? "",
      watchlist: 312,
      rated: signal === "COLD_START" ? 0 : 579,
      watched: 640,
      skippedRows: 2,
      skipped: ["ratings.csv row 41: no year", "watchlist.csv row 208: empty title"],
      missingFiles: [],
      queued: TOTAL,
    };
    return json(res, 201);
  }

  if (method === "POST" && path === "/api/members/sample") return json({ memberId: SAMPLE_ID, sample: true });

  const match = /^\/api\/members\/([^/]+)(\/.*)$/.exec(path);
  if (!match) return problem(404, "Not Found", "No such endpoint.");
  const id = decodeURIComponent(match[1] ?? "");
  const rest = match[2] ?? "";
  const m = memberFor(id);
  if (!m) return problem(404, "Not Found", "No member with that id.");

  if (method === "GET" && rest === "/jobs") return json(jobsFor(m));

  if (method === "PUT" && rest === "/export") {
    const auth = new Headers(init?.headers).get("Authorization");
    if (!m.token || auth !== `Bearer ${m.token}`) return problem(403, "Forbidden", "Wrong or missing edit key.");
    const file = init?.body instanceof FormData ? init.body.get("export") : null;
    const name = file instanceof File ? file.name.toLowerCase() : "";
    if (name.includes("bad")) return problem(400, "Invalid export", "watchlist.csv is missing from the export.");
    m.createdAt = Date.now();
    m.seen.clear();
    const res: Omit<UploadResponse, "editToken"> = {
      memberId: id,
      watchlist: 318,
      rated: 590,
      watched: 652,
      skippedRows: 0,
      skipped: [],
      missingFiles: [],
      queued: TOTAL,
    };
    return json(res);
  }

  if (method === "GET" && rest === "/picks") {
    const mode: Mode = url.searchParams.get("mode") === "backlog" ? "backlog" : "tonight";
    const exclude = new Set((url.searchParams.get("exclude") ?? "").split(",").filter(Boolean).map(Number));
    const filmParam = url.searchParams.get("film");
    const available = pool(mode, m).filter((c) => !exclude.has(c.tmdbId));
    const cards = deal(available, filmParam ? Number(filmParam) : null).map((c) => shape(c, m.signal));
    const body: PicksResponse = { mode, signal: m.signal, cards };
    return json(body);
  }

  if (method === "GET" && rest === "/profile") {
    if (m.signal === "COLD_START") return json({ ...PROFILE, rated: 0, higher: [], lower: [] });
    return json(PROFILE);
  }

  const seen = /^\/films\/(\d+)\/seen$/.exec(rest);
  if (method === "POST" && seen) {
    const auth = new Headers(init?.headers).get("Authorization");
    if (!m.token || auth !== `Bearer ${m.token}`) return problem(403, "Forbidden", "Wrong or missing edit key.");
    const tmdbId = Number(seen[1]);
    if (!FILMS.some((f) => f.tmdbId === tmdbId)) return problem(404, "Not Found", "That film isn't on this list.");
    m.seen.add(tmdbId);
    return new Response(null, { status: 204 });
  }

  return problem(404, "Not Found", "No such endpoint.");
}

export function installMock(): void {
  const real = window.fetch.bind(window);
  window.fetch = (input: RequestInfo | URL, init?: RequestInit) => {
    const raw = typeof input === "string" ? input : input instanceof URL ? input.href : input.url;
    const url = new URL(raw, window.location.origin);
    if (url.origin === window.location.origin && url.pathname.startsWith("/api/")) return handle(url, init);
    return real(input, init);
  };
  console.info("[mock] Backburner mock API installed");
}
