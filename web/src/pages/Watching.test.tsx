import { act, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { expect, it, vi } from "vitest";
import { makeCard } from "../test/cards";
import { Watching } from "./Watching";

// The confetti is fetched on demand. After a redeploy its old file is gone, so the fetch fails
vi.mock("../components/Confetti", () => {
  throw new Error("Failed to fetch dynamically imported module");
});

it("still shows the pick when the confetti can't load", async () => {
  render(
    <MemoryRouter>
      <Watching memberId="m1" card={makeCard(949, { title: "Heat" })} onBack={() => {}} />
    </MemoryRouter>,
  );

  expect(screen.getByRole("heading", { name: "Heat" })).toBeInTheDocument();
  // Wait on the same failed load the page is waiting on, then let React handle it.
  // Unhandled, the error unmounts the whole app and leaves a black screen
  await expect(import("../components/Confetti")).rejects.toThrow();
  await act(async () => {});
  expect(screen.getByRole("heading", { name: "Heat" })).toBeInTheDocument();
});
