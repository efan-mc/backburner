import type { Mode } from "../types";

interface Props {
  mode: Mode;
  count: number;
  onRedeal: () => void;
}

export function EmptyPicks({ mode, count, onRedeal }: Props) {
  return (
    <div className="empty">
      <div className="kicker">That's all your picks</div>
      <h2>Nothing grabbed you tonight?</h2>
      <p>
        {count > 0 ? `You've been through ${count === 1 ? "your top pick" : `your top ${count}`}. ` : "There's nothing left to deal here. "}
        Deal again for a fresh order, or switch to {mode === "tonight" ? "clearing the backlog" : "tonight's picks"}.
      </p>
      <button type="button" className="primary" onClick={onRedeal}>
        Deal again
      </button>
    </div>
  );
}
