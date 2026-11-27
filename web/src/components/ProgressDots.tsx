import type { Card } from "../types";
import type { Verdict } from "../picks/reducer";

interface Props {
  cards: Card[];
  topId: number | null;
  verdicts: Record<number, Verdict>;
}

export function ProgressDots({ cards, topId, verdicts }: Props) {
  const done = cards.filter((c) => verdicts[c.tmdbId]).length;
  return (
    <div className="dots" role="img" aria-label={cards.length ? `${done} of ${cards.length} picks decided` : "No picks"}>
      {cards.map((c) => (
        <i key={c.tmdbId} className={c.tmdbId === topId ? "on" : verdicts[c.tmdbId] ? "done" : undefined} />
      ))}
    </div>
  );
}
