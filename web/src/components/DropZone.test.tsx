import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import { TOO_LARGE } from "../lib/upload";
import { DropZone } from "./DropZone";

function problem(status: number, detail: string, headers: Record<string, string> = {}) {
  return new Response(JSON.stringify({ title: "x", status, detail }), { status, headers });
}

const zip = (name = "letterboxd-export.zip", bytes = 10) =>
  new File([new Uint8Array(bytes)], name, { type: "application/zip" });

async function upload(file: File) {
  const user = userEvent.setup({ applyAccept: false });
  await user.upload(screen.getByTestId("file-input"), file);
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

describe("DropZone errors", () => {
  it("shows the server's message for a 400", async () => {
    vi.stubGlobal("fetch", vi.fn(() => Promise.resolve(problem(400, "watchlist.csv is missing"))));
    render(<DropZone onUploaded={() => {}} />);
    await upload(zip());
    expect(await screen.findByRole("alert")).toHaveTextContent("watchlist.csv is missing");
  });

  it("shows the size message for a 413", async () => {
    vi.stubGlobal("fetch", vi.fn(() => Promise.resolve(problem(413, "too large"))));
    render(<DropZone onUploaded={() => {}} />);
    await upload(zip());
    expect(await screen.findByRole("alert")).toHaveTextContent(TOO_LARGE);
  });

  it("rejects a file over 20 MB without uploading", async () => {
    const fetch = vi.fn();
    vi.stubGlobal("fetch", fetch);
    render(<DropZone onUploaded={() => {}} />);
    await upload(zip("big.zip", 20 * 1024 * 1024 + 1));
    expect(await screen.findByRole("alert")).toHaveTextContent(TOO_LARGE);
    expect(fetch).not.toHaveBeenCalled();
  });

  it("rejects a non-zip without uploading", async () => {
    const fetch = vi.fn();
    vi.stubGlobal("fetch", fetch);
    render(<DropZone onUploaded={() => {}} />);
    await upload(new File(["a,b"], "watchlist.csv", { type: "text/csv" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("isn't a .zip");
    expect(fetch).not.toHaveBeenCalled();
  });

  it("on 503 says it's busy, waits Retry-After, retries once and succeeds", async () => {
    const ok = { memberId: "m1", editToken: "t" };
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(problem(503, "busy", { "Retry-After": "1" }))
      .mockResolvedValueOnce(new Response(JSON.stringify(ok), { status: 201 }));
    vi.stubGlobal("fetch", fetch);
    const onUploaded = vi.fn();
    render(<DropZone onUploaded={onUploaded} />);
    await upload(zip());
    expect(await screen.findByText("Busy right now, trying again…")).toBeInTheDocument();
    await vi.waitFor(() => expect(onUploaded).toHaveBeenCalledWith(ok), { timeout: 2500 });
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it("after a second 503 gives up with a message", async () => {
    const fetch = vi.fn(() => Promise.resolve(problem(503, "busy", { "Retry-After": "1" })));
    vi.stubGlobal("fetch", fetch);
    render(<DropZone onUploaded={() => {}} />);
    await upload(zip());
    expect(await screen.findByRole("alert", {}, { timeout: 2500 })).toHaveTextContent("Still busy");
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it("429 shows the server's message and does not retry", async () => {
    const fetch = vi.fn(() =>
      Promise.resolve(problem(429, "Too many uploads from this address, try again later", { "Retry-After": "1" })),
    );
    vi.stubGlobal("fetch", fetch);
    render(<DropZone onUploaded={() => {}} />);
    await upload(zip());
    expect(await screen.findByRole("alert")).toHaveTextContent("Too many uploads from this address, try again later");
    await new Promise((r) => setTimeout(r, 1300));
    expect(fetch).toHaveBeenCalledTimes(1);
    expect(screen.queryByText("Busy right now, trying again\u2026")).toBeNull();
  });

  it("network failure gets a plain message", async () => {
    vi.stubGlobal("fetch", vi.fn(() => Promise.reject(new TypeError("Failed to fetch"))));
    render(<DropZone onUploaded={() => {}} />);
    await upload(zip());
    expect(await screen.findByRole("alert")).toHaveTextContent("Couldn't reach Backburner");
  });
});
