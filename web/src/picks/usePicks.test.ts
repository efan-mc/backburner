import { renderHook, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { cards } from "../test/cards";
import { currentMode } from "./reducer";
import { usePicks } from "./usePicks";

const ok = (ids: number[]) =>
  new Response(JSON.stringify({ mode: "tonight", signal: "NORMAL", cards: cards(...ids) }), {
    headers: { "Content-Type": "application/json" },
  });

const problem = (status: number) =>
  new Response(JSON.stringify({ type: "about:blank", title: "T", status, detail: "d" }), {
    status,
    headers: { "Content-Type": "application/problem+json" },
  });

/** Answers each fetch with the next response in line. */
function stubFetchSequence(...responses: Response[]) {
  const fn = vi.fn(() => Promise.resolve(responses.shift() ?? problem(500)));
  vi.stubGlobal("fetch", fn);
  return fn;
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("usePicks top-up", () => {
  it("sends the member to Lost when their list disappears mid-round", async () => {
    // One card dealt, so the top-up fires straight away and finds the list gone
    stubFetchSequence(ok([1]), problem(404));
    const onNotFound = vi.fn();

    renderHook(() => usePicks("m1", null, onNotFound));

    await waitFor(() => expect(onNotFound).toHaveBeenCalledOnce());
  });

  it("tries a failed top-up again instead of ending the round", async () => {
    const fetch = stubFetchSequence(ok([1]), problem(503), ok([2, 3]));

    const { result } = renderHook(() => usePicks("m1", null, () => {}));

    await waitFor(() => expect(currentMode(result.current.state).queue).toEqual([1, 2, 3]), { timeout: 3000 });
    expect(fetch).toHaveBeenCalledTimes(3);
  });
});
