import type { Jobs, Mode, PicksResponse, Profile, SampleResponse, UploadResponse } from "./types";

/** An API failure. status 0 means the request never got a response (network down, CORS, aborted). */
export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly detail: string;
  /** Seconds to wait before retrying, from the Retry-After header; null when absent. */
  readonly retryAfter: number | null;

  constructor(status: number, title: string, detail: string, retryAfter: number | null = null) {
    super(detail || title);
    this.name = "ApiError";
    this.status = status;
    this.title = title;
    this.detail = detail;
    this.retryAfter = retryAfter;
  }
}

/** For a member's own endpoints: 404 is an expired list, 400 an id that was never a list (mistyped link). Both are "lost". */
export function isMissingList(e: unknown): boolean {
  return e instanceof ApiError && (e.status === 404 || e.status === 400);
}

export function parseRetryAfter(header: string | null, now: number = Date.now()): number | null {
  if (header == null || header.trim() === "") return null;
  const trimmed = header.trim();
  if (/^\d+$/.test(trimmed)) return Number(trimmed);
  const at = Date.parse(trimmed);
  if (Number.isNaN(at)) return null;
  return Math.max(0, Math.ceil((at - now) / 1000));
}

async function toApiError(res: Response): Promise<ApiError> {
  let title = res.statusText || "Request failed";
  let detail = "";
  try {
    const body: unknown = await res.json();
    if (body && typeof body === "object") {
      const p = body as Record<string, unknown>;
      if (typeof p.title === "string") title = p.title;
      if (typeof p.detail === "string") detail = p.detail;
    }
  } catch {
    // not JSON; keep the status text
  }
  return new ApiError(res.status, title, detail, parseRetryAfter(res.headers.get("Retry-After")));
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let res: Response;
  try {
    res = await fetch(path, { ...init, headers: { Accept: "application/json", ...init?.headers } });
  } catch (e) {
    if (e instanceof DOMException && e.name === "AbortError") throw e;
    throw new ApiError(0, "Network error", "Couldn't reach the server.");
  }
  if (!res.ok) throw await toApiError(res);
  if (res.status === 204) return undefined as T;
  return (await res.json()) as T;
}

const member = (id: string) => `/api/members/${encodeURIComponent(id)}`;

export function uploadExport(file: File, signal?: AbortSignal): Promise<UploadResponse> {
  const body = new FormData();
  body.append("export", file);
  return request<UploadResponse>("/api/members", { method: "POST", body, signal });
}

/** Re-upload to an existing list. The response has no editToken; the stored one stays valid. */
export function reuploadExport(id: string, file: File, editToken: string, signal?: AbortSignal): Promise<UploadResponse> {
  const body = new FormData();
  body.append("export", file);
  return request<UploadResponse>(`${member(id)}/export`, {
    method: "PUT",
    body,
    signal,
    headers: { Authorization: `Bearer ${editToken}` },
  });
}

export function createSample(): Promise<SampleResponse> {
  return request<SampleResponse>("/api/members/sample", { method: "POST" });
}

export function getJobs(id: string, signal?: AbortSignal): Promise<Jobs> {
  return request<Jobs>(`${member(id)}/jobs`, { signal });
}

export interface PicksQuery {
  mode: Mode;
  exclude?: readonly number[];
  film?: number | null;
}

/** The server answers 400 above this many (PicksController.MAX_EXCLUDES), which would read as a lost list. */
export const MAX_EXCLUDES = 500;

export function picksUrl(id: string, q: PicksQuery): string {
  const params = new URLSearchParams({ mode: q.mode });
  // Excludes are oldest first, so the ones dropped are the films passed on longest ago
  if (q.exclude && q.exclude.length > 0) params.set("exclude", q.exclude.slice(-MAX_EXCLUDES).join(","));
  if (q.film != null) params.set("film", String(q.film));
  return `${member(id)}/picks?${params.toString()}`;
}

export function getPicks(id: string, q: PicksQuery, signal?: AbortSignal): Promise<PicksResponse> {
  return request<PicksResponse>(picksUrl(id, q), { signal });
}

export function markSeen(id: string, tmdbId: number, editToken: string): Promise<undefined> {
  return request<undefined>(`${member(id)}/films/${tmdbId}/seen`, {
    method: "POST",
    headers: { Authorization: `Bearer ${editToken}` },
  });
}

export function getProfile(id: string, signal?: AbortSignal): Promise<Profile> {
  return request<Profile>(`${member(id)}/profile`, { signal });
}
