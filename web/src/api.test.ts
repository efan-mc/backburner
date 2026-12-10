import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, getJobs, getPicks, markSeen, parseRetryAfter, picksUrl, reuploadExport, uploadExport } from "./api";

function problem(status: number, detail: string, headers: Record<string, string> = {}) {
  return new Response(JSON.stringify({ type: "about:blank", title: "T", status, detail }), {
    status,
    headers: { "Content-Type": "application/problem+json", ...headers },
  });
}

const zip = () => new File(["PK"], "export.zip", { type: "application/zip" });

function stubFetch(res: Response | Error) {
  const fn = vi.fn(() => (res instanceof Error ? Promise.reject(res) : Promise.resolve(res)));
  vi.stubGlobal("fetch", fn);
  return fn;
}

async function caught(p: Promise<unknown>): Promise<ApiError> {
  try {
    await p;
  } catch (e) {
    if (e instanceof ApiError) return e;
    throw e;
  }
  throw new Error("expected a rejection");
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("api error mapping", () => {
  it("400 carries the server's detail", async () => {
    stubFetch(problem(400, "watchlist.csv is missing"));
    const e = await caught(uploadExport(zip()));
    expect(e.status).toBe(400);
    expect(e.detail).toBe("watchlist.csv is missing");
    expect(e.retryAfter).toBeNull();
  });

  it("413 maps to status 413", async () => {
    stubFetch(problem(413, "too big"));
    expect((await caught(uploadExport(zip()))).status).toBe(413);
  });

  it("503 reads Retry-After seconds", async () => {
    stubFetch(problem(503, "busy", { "Retry-After": "7" }));
    const e = await caught(uploadExport(zip()));
    expect(e.status).toBe(503);
    expect(e.retryAfter).toBe(7);
  });

  it("429 keeps detail and Retry-After", async () => {
    stubFetch(problem(429, "Too many uploads", { "Retry-After": "600" }));
    const e = await caught(uploadExport(zip()));
    expect(e.status).toBe(429);
    expect(e.detail).toBe("Too many uploads");
    expect(e.retryAfter).toBe(600);
  });

  it("404 from jobs", async () => {
    stubFetch(problem(404, "no member"));
    expect((await caught(getJobs("abc"))).status).toBe(404);
  });

  it("403 from seen, and sends the bearer token", async () => {
    const fn = stubFetch(problem(403, "wrong key"));
    const e = await caught(markSeen("abc", 107, "tok"));
    expect(e.status).toBe(403);
    const init = (fn.mock.calls[0] as unknown as [string, RequestInit])[1];
    expect(new Headers(init.headers).get("Authorization")).toBe("Bearer tok");
    expect(init.method).toBe("POST");
  });

  it("non-JSON error bodies fall back to the status text", async () => {
    stubFetch(new Response("<html>", { status: 502, statusText: "Bad Gateway" }));
    const e = await caught(getJobs("abc"));
    expect(e.status).toBe(502);
    expect(e.title).toBe("Bad Gateway");
    expect(e.detail).toBe("");
  });

  it("a network failure becomes status 0", async () => {
    stubFetch(new TypeError("Failed to fetch"));
    expect((await caught(getJobs("abc"))).status).toBe(0);
  });

  it("204 resolves to undefined", async () => {
    stubFetch(new Response(null, { status: 204 }));
    await expect(markSeen("abc", 1, "tok")).resolves.toBeUndefined();
  });
});

describe("requests", () => {
  it("upload posts multipart with the export field", async () => {
    const fn = stubFetch(new Response(JSON.stringify({ memberId: "m" }), { status: 201 }));
    await uploadExport(zip());
    const [url, init] = fn.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("/api/members");
    expect((init.body as FormData).get("export")).toBeInstanceOf(File);
  });

  it("re-upload PUTs multipart to the member with the bearer token", async () => {
    const fn = stubFetch(new Response(JSON.stringify({ memberId: "m1" }), { status: 200 }));
    await reuploadExport("m1", zip(), "tok");
    const [url, init] = fn.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("/api/members/m1/export");
    expect(init.method).toBe("PUT");
    expect(new Headers(init.headers).get("Authorization")).toBe("Bearer tok");
    expect((init.body as FormData).get("export")).toBeInstanceOf(File);
  });

  it("builds the picks query with mode, exclude and film", async () => {
    expect(picksUrl("m1", { mode: "backlog", exclude: [1, 2, 3], film: 123 })).toBe(
      "/api/members/m1/picks?mode=backlog&exclude=1%2C2%2C3&film=123",
    );
    expect(picksUrl("m1", { mode: "tonight", exclude: [] })).toBe("/api/members/m1/picks?mode=tonight");
    const fn = stubFetch(new Response(JSON.stringify({ mode: "tonight", signal: "NORMAL", cards: [] })));
    await getPicks("m1", { mode: "tonight" });
    expect(fn).toHaveBeenCalledOnce();
  });

  it("never sends more excludes than the server accepts, keeping the most recent", () => {
    const ids = Array.from({ length: 600 }, (_, i) => i + 1);
    const sent = new URL(picksUrl("m1", { mode: "tonight", exclude: ids }), "http://x").searchParams.get("exclude") ?? "";
    const kept = sent.split(",").map(Number);
    expect(kept).toHaveLength(500);
    expect(kept[0]).toBe(101);
    expect(kept[499]).toBe(600);
  });

  it("parses Retry-After as seconds or an HTTP date", () => {
    expect(parseRetryAfter("12")).toBe(12);
    expect(parseRetryAfter(null)).toBeNull();
    expect(parseRetryAfter("soon")).toBeNull();
    const now = Date.parse("2026-11-25T12:00:00Z");
    expect(parseRetryAfter("Wed, 25 Nov 2026 12:00:30 GMT", now)).toBe(30);
  });
});

describe("isMissingList", () => {
  it("treats an expired list (404) and a malformed id (400) as lost, nothing else", async () => {
    const { ApiError, isMissingList } = await import("./api");
    const err = (status: number) => new ApiError(status, "t", "d");
    expect(isMissingList(err(404))).toBe(true);
    expect(isMissingList(err(400))).toBe(true);
    expect(isMissingList(err(403))).toBe(false);
    expect(isMissingList(err(500))).toBe(false);
    expect(isMissingList(new Error("network"))).toBe(false);
  });
});
