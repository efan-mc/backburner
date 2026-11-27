import confetti from "canvas-confetti";
import { useEffect } from "react";

// Amber and cream only, it reads as a premiere rather than a party
const COLOURS = ["#e0a84a", "#efc77f", "#efe9df"];

/** A short burst in the accent colours; canvas-confetti also skips itself under reduced motion. */
export function Confetti() {
  useEffect(() => {
    // Waits for the lights to go down and the poster to rise
    const timer = setTimeout(() => void confetti({
      particleCount: 60,
      spread: 75,
      startVelocity: 38,
      ticks: 140,
      origin: { x: 0.5, y: 0.4 },
      colors: COLOURS,
      shapes: ["square"],
      scalar: 0.8,
      disableForReducedMotion: true,
      zIndex: 40,
    }), 1200);
    return () => {
      clearTimeout(timer);
      confetti.reset();
    };
  }, []);
  return null;
}
