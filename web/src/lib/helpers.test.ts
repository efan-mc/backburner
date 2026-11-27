import { describe, expect, it } from "vitest";
import { cards } from "../test/cards";
import { upNextWindow } from "../picks/upNext";
import { swipeDir, swipeProgress } from "../picks/swipe";
import { addedAgo, barStyle, onListFor, signed } from "./format";
import { palette } from "./images";
import { gridCells } from "./matchGrid";
import { readMember, writeMember } from "./storage";

describe("format", () => {
  it("signs values with a real minus", () => {
    expect(signed(0.44)).toBe("+0.4");
    expect(signed(-0.36)).toBe("−0.4");
    expect(signed(0.01)).toBe("0.0");
  });
  it("caps bars at 48% each side of centre", () => {
    expect(barStyle(0.3)).toEqual({ left: "50%", width: "30%" });
    expect(barStyle(-2)).toEqual({ left: "2%", width: "48%" });
  });
  it("describes how long ago a film was added", () => {
    const now = new Date("2026-11-25");
    expect(addedAgo("2020-11-01", now)).toBe("Added 6 years ago");
    expect(addedAgo("2026-11-20", now)).toBe("Added recently");
    expect(addedAgo("nope", now)).toBeNull();
  });
});

describe("swipe", () => {
  it("chooses seen for a mostly-upward drag past 60% of the threshold", () => {
    expect(swipeDir(10, -80)).toBe("seen");
    expect(swipeDir(10, -40)).toBe("yes");
    expect(swipeDir(-120, -20)).toBe("no");
    expect(swipeProgress(55, 0)).toBe(0.5);
    expect(swipeProgress(300, 0)).toBe(1);
  });
});

describe("palette", () => {
  it("is stable per id", () => {
    expect(palette(107)).toEqual(palette(107));
    expect(palette(107)).not.toEqual(palette(108));
  });
});

describe("match grid", () => {
  it("lights cells in proportion and marks failures", () => {
    const cells = gridCells({ total: 100, matched: 45, failed: 5, pending: 50, done: false, posters: [] });
    expect(cells.filter((c) => c !== "wait")).toHaveLength(15);
    expect(cells.filter((c) => c === "x").length).toBeGreaterThanOrEqual(1);
    expect(gridCells(null).every((c) => c === "wait")).toBe(true);
  });
});

describe("up next window", () => {
  it("shows recent decisions then upcoming, never the top card, max 7", () => {
    const dealt = cards(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    const v = { 1: "pass", 2: "pass", 3: "seen", 4: "pass" } as const;
    const ids = upNextWindow(dealt, 5, v).map((c) => c.tmdbId);
    expect(ids).toEqual([2, 3, 4, 6, 7, 8, 9]);
  });
});

describe("storage", () => {
  it("round-trips and survives broken storage", () => {
    writeMember("m1", { editToken: "abc" });
    writeMember("m1", { sample: true });
    expect(readMember("m1")).toEqual({ editToken: "abc", sample: true });
    writeMember("m1", { editToken: undefined });
    expect(readMember("m1").editToken).toBe("abc");
    window.localStorage.setItem("tr:m2", "{not json");
    expect(readMember("m2")).toEqual({});
    const orig = Storage.prototype.getItem;
    Storage.prototype.getItem = () => {
      throw new Error("blocked");
    };
    try {
      expect(readMember("m1")).toEqual({});
      expect(() => writeMember("m1", { editToken: "x" })).not.toThrow();
    } finally {
      Storage.prototype.getItem = orig;
    }
  });
});

describe("onListFor", () => {
  const now = Date.parse("2026-11-25");
  it("uses days under a month, then months, then years and months", () => {
    expect(onListFor("2026-11-24", now)).toBe("1 day");
    expect(onListFor("2026-11-13", now)).toBe("12 days");
    expect(onListFor("2026-06-25", now)).toBe("5m");
    expect(onListFor("2024-08-20", now)).toBe("2y 3m");
    expect(onListFor("2024-11-20", now)).toBe("2y");
    expect(onListFor("garbage", now)).toBeNull();
  });
});
