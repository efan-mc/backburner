import { expect, test, type Page } from "@playwright/test";
import path from "node:path";
import { fileURLToPath } from "node:url";

const FIXTURE = path.join(path.dirname(fileURLToPath(import.meta.url)), "fixtures", "letterboxd-export.zip");

const topCard = (page: Page) => page.getByTestId("top-card");
const topTitle = (page: Page) => topCard(page).locator(".ctitle").innerText();

/** Drag the top card by (dx, dy): mouse on desktop, real touch events on the mobile project. */
async function drag(page: Page, dx: number, dy: number, touch: boolean) {
  const box = await topCard(page).boundingBox();
  if (!box) throw new Error("no top card");
  const x0 = box.x + box.width / 2;
  const y0 = box.y + box.height / 2;
  const steps = 12;
  if (touch) {
    const cdp = await page.context().newCDPSession(page);
    await cdp.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: x0, y: y0 }] });
    for (let i = 1; i <= steps; i++) {
      await cdp.send("Input.dispatchTouchEvent", {
        type: "touchMove",
        touchPoints: [{ x: x0 + (dx * i) / steps, y: y0 + (dy * i) / steps }],
      });
    }
    await cdp.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
    await cdp.detach();
  } else {
    await page.mouse.move(x0, y0);
    await page.mouse.down();
    for (let i = 1; i <= steps; i++) await page.mouse.move(x0 + (dx * i) / steps, y0 + (dy * i) / steps);
    await page.mouse.up();
  }
}

test("upload, swipe, watch and the sample list", async ({ page, hasTouch }) => {
  const errors: string[] = [];
  page.on("pageerror", (e) => errors.push(e.message));
  page.on("console", (m) => {
    if (m.type() === "error") errors.push(m.text());
  });

  // Landing
  await page.goto("/");
  await expect(page.getByRole("heading", { level: 1 })).toContainText("Get your watchlist off the back burner.");
  await expect(page.getByText("This website uses TMDB and the TMDB APIs", { exact: false })).toBeVisible();

  // Upload -> matching
  await page.getByTestId("file-input").setInputFiles(FIXTURE);
  await expect(page).toHaveURL(/\/m\/[^/]+$/);
  await expect(page.getByRole("heading", { name: "Save your link and edit key" })).toBeVisible();
  const open = page.getByRole("button", { name: "See tonight's picks" });
  await expect(open).toBeEnabled({ timeout: 60_000 });
  await open.click();

  // Picks: flip
  await expect(topCard(page)).toBeVisible();
  await expect(page.getByTestId("announcer")).not.toBeEmpty();
  const inner = topCard(page).locator(".inner");
  await topCard(page).click();
  await expect(topCard(page)).toHaveClass(/flipped/);
  await expect(inner).toHaveAttribute("data-face", "back");
  await expect(topCard(page).getByTestId("card-back")).toBeVisible();
  await expect(topCard(page).locator(".face.front")).toBeHidden();
  // Settled flat: no leftover rotation (a mirrored face would show up as a non-identity transform).
  await expect.poll(() => inner.evaluate((e) => getComputedStyle(e).transform)).toMatch(/^(none|matrix\(1, 0, 0, 1, 0, 0\))$/);
  await topCard(page).click();
  await expect(topCard(page)).not.toHaveClass(/flipped/);
  await expect(inner).toHaveAttribute("data-face", "front");
  await expect(topCard(page).locator(".face.front")).toBeVisible();

  // Swipe left
  const first = await topTitle(page);
  await drag(page, -240, 0, hasTouch);
  await expect.poll(() => topTitle(page)).not.toBe(first);

  // Seen it (the upload stored the edit key, so this goes to the server)
  const second = await topTitle(page);
  await page.getByRole("button", { name: "Seen it" }).click();
  await expect.poll(() => topTitle(page)).not.toBe(second);
  await expect(page.getByText(`Marked as seen: ${second}`)).toBeVisible();

  // Backlog, watch, back
  await page.getByRole("radio", { name: "Clear the backlog" }).click();
  await expect(page.getByRole("heading", { name: "Up next from your backlog" })).toBeVisible();
  await expect(topCard(page)).toBeVisible();
  const backlogTop = await topTitle(page);
  await page.getByRole("button", { name: "Watch" }).click();
  await expect(page.getByText("Tonight you're watching")).toBeVisible();
  await expect(page.getByRole("heading", { level: 1, name: backlogTop })).toBeVisible();
  await expect(page.locator(".wfacts").getByText("Ends around")).toBeVisible();
  await page.getByRole("button", { name: "Back to your picks" }).click();
  await expect.poll(() => topTitle(page)).toBe(backlogTop);

  // Sample list
  await page.goto("/");
  await page.getByRole("button", { name: "Try a sample watchlist" }).click();
  await expect(topCard(page)).toBeVisible();
  await expect(page.getByText("The sample list can't be changed").first()).toBeAttached();

  // Unknown member. The browser logs the API's 400/404 for it as a console error, which is expected here
  const errorsBeforeLostPage = [...errors];
  await page.goto("/m/this-list-does-not-exist");
  await expect(page.getByRole("heading", { name: "This list has expired or the link is wrong" })).toBeVisible();

  const scroll = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
  expect(scroll).toBeLessThanOrEqual(0);
  expect(errorsBeforeLostPage).toEqual([]);
});
