import { expect, test } from "@playwright/test";

// Restarting a spring on every pointermove fed Firefox's timing back into the spring's velocity,
// and the tilt grew without bound. A real mouse fires far faster than page.mouse can, so the events
// are dispatched in-page at mouse rate.
test("hover tilt stays within its 3 degrees", async ({ page, hasTouch }) => {
  test.skip(hasTouch, "the tilt follows a mouse only");

  await page.goto("/");
  await page.getByRole("button", { name: "Try a sample watchlist" }).click();
  const card = page.getByTestId("top-card");
  await expect(card).toBeVisible();

  const worst = await card.evaluate(
    (el) =>
      new Promise<number>((done) => {
        const tilt = el.querySelector<HTMLElement>(".tilt");
        if (!tilt) throw new Error("no tilt wrapper on the top card");
        const r = el.getBoundingClientRect();
        const cx = r.left + r.width / 2;
        const cy = r.top + r.height / 2;
        let max = 0;
        let running = true;
        const sample = () => {
          for (const m of tilt.style.transform.matchAll(/rotate[XY]\(([-\d.e]+)deg\)/g)) {
            max = Math.max(max, Math.abs(Number(m[1])));
          }
          if (running) requestAnimationFrame(sample);
        };
        requestAnimationFrame(sample);
        let i = 0;
        const move = () => {
          const d = Math.min(++i * 0.5, 80);
          el.dispatchEvent(
            new PointerEvent("pointermove", { bubbles: true, clientX: cx + d, clientY: cy - d * 0.6, pointerType: "mouse" }),
          );
          if (i < 300) setTimeout(move, 8);
          else
            setTimeout(() => {
              running = false;
              done(max);
            }, 500);
        };
        move();
      }),
  );
  expect(worst).toBeGreaterThan(0);
  expect(worst).toBeLessThanOrEqual(3);
});
