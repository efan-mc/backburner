import type { Signal } from "../types";
import { SIGNAL_TEXT } from "../lib/signal";

export function SignalLine({ signal }: { signal: Signal | null }) {
  const text = signal ? SIGNAL_TEXT[signal] : null;
  if (!text) return null;
  return <p className="signal">{text}</p>;
}
