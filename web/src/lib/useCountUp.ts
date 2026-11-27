import { useEffect, useRef, useState } from "react";
import { useReducedMotion } from "./useReducedMotion";

/**
 * Tweens a number from where it was to `target` over `ms`, ease-out.
 * from0 starts the first run at 0 (a card arriving); otherwise the first value shows as-is (a counter mid-way)
 */
export function useCountUp(target: number, ms = 400, from0 = false): number {
  const reduced = useReducedMotion();
  const [value, setValue] = useState(from0 && !reduced ? 0 : target);
  const shown = useRef(value);

  useEffect(() => {
    if (reduced || typeof requestAnimationFrame !== "function") {
      shown.current = target;
      return;
    }
    const start = shown.current;
    if (start === target) return;
    const t0 = performance.now();
    let frame = 0;
    const step = (now: number) => {
      const p = Math.min(1, (now - t0) / ms);
      const eased = 1 - Math.pow(1 - p, 3);
      const v = start + (target - start) * eased;
      shown.current = v;
      setValue(v);
      if (p < 1) frame = requestAnimationFrame(step);
    };
    frame = requestAnimationFrame(step);
    return () => cancelAnimationFrame(frame);
  }, [target, ms, reduced]);

  // Reduced motion shows the real number straight away
  return reduced || typeof requestAnimationFrame !== "function" ? target : value;
}
