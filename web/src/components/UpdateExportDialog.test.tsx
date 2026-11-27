import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes, useLocation } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { readMember, writeMember } from "../lib/storage";
import { UpdateExportDialog, WRONG_KEY } from "./UpdateExportDialog";

const zip = () => new File([new Uint8Array(10)], "export.zip", { type: "application/zip" });
const problem = (status: number, detail: string) => new Response(JSON.stringify({ status, detail }), { status });

function Where() {
  const loc = useLocation();
  return <div data-testid="where">{loc.pathname + (loc.state ? " reupload" : "")}</div>;
}

function setup(memberId: string, onNotFound = vi.fn()) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={[`/m/${memberId}`]}>
        <Routes>
          <Route
            path="/m/:id"
            element={
              <>
                <UpdateExportDialog memberId={memberId} open onOpenChange={() => {}} onNotFound={onNotFound} />
                <Where />
              </>
            }
          />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return { onNotFound };
}

const upload = (user: ReturnType<typeof userEvent.setup>) => user.upload(screen.getByTestId("file-input"), zip());

beforeEach(() => window.localStorage.clear());
afterEach(() => vi.unstubAllGlobals());

describe("UpdateExportDialog", () => {
  it("asks for the key first, then a 403 sends you back to it with an error", async () => {
    vi.stubGlobal("fetch", vi.fn(() => Promise.resolve(problem(403, "nope"))));
    const user = userEvent.setup({ applyAccept: false });
    setup("u1");
    await user.click(screen.getByRole("button", { name: "Continue" }));
    expect(screen.getByRole("alert")).toHaveTextContent("Paste your edit key first.");
    await user.type(screen.getByTestId("edit-key-input"), "wrong-key");
    await user.click(screen.getByRole("button", { name: "Continue" }));
    await upload(user);
    expect(await screen.findByRole("alert")).toHaveTextContent(WRONG_KEY);
    expect(screen.getByTestId("edit-key-input")).toBeInTheDocument();
    expect(readMember("u1").editToken).toBeUndefined();
  });

  it("re-uploads with the stored key, keeps it, and goes to the matching screen", async () => {
    writeMember("u2", { editToken: "good" });
    const fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify({ memberId: "u2", queued: 5 }), { status: 200 })));
    vi.stubGlobal("fetch", fetch);
    const user = userEvent.setup({ applyAccept: false });
    setup("u2");
    expect(screen.queryByTestId("edit-key-input")).toBeNull();
    await upload(user);
    expect(await screen.findByText("/m/u2 reupload")).toBeInTheDocument();
    const init = (fetch.mock.calls[0] as unknown as [string, RequestInit])[1];
    expect(new Headers(init.headers).get("Authorization")).toBe("Bearer good");
    expect(readMember("u2").editToken).toBe("good");
  });

  it("404 hands over to the expired page", async () => {
    writeMember("u3", { editToken: "k" });
    vi.stubGlobal("fetch", vi.fn(() => Promise.resolve(problem(404, "gone"))));
    const user = userEvent.setup({ applyAccept: false });
    const { onNotFound } = setup("u3");
    await upload(user);
    await vi.waitFor(() => expect(onNotFound).toHaveBeenCalled());
  });
});
