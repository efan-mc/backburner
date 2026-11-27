import type { Signal } from "../types";

export const SIGNAL_TEXT: Record<Signal, string | null> = {
  NORMAL: null,
  COLD_START: "No ratings yet — ranking by TMDB rating.",
  LOW_SIGNAL: "Your taste isn't adding much yet — these are mostly the audience's picks.",
};
