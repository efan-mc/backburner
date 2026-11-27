import { Eye, Play, X } from "lucide-react";
import type { SwipeDir } from "./CardStack";

interface Props {
  hot: SwipeDir | null;
  disabled: boolean;
  onAction: (dir: SwipeDir) => void;
}

export function ActionBar({ hot, disabled, onAction }: Props) {
  const cls = (dir: SwipeDir, extra = "") => `btn ${extra} ${dir}${hot === dir ? " hot" : ""}`;
  return (
    <>
      <div className="actions">
        <div className="act">
          <button type="button" className={cls("no")} aria-label="Not tonight" disabled={disabled} onClick={() => onAction("no")}>
            <X strokeWidth={2.4} aria-hidden="true" />
          </button>
          <span aria-hidden="true">Not tonight</span>
        </div>
        <div className="act">
          <button type="button" className={cls("seen", "sm")} aria-label="Seen it" disabled={disabled} onClick={() => onAction("seen")}>
            <Eye strokeWidth={2} aria-hidden="true" />
          </button>
          <span aria-hidden="true">Seen it</span>
        </div>
        <div className="act">
          <button type="button" className={cls("yes")} aria-label="Watch" disabled={disabled} onClick={() => onAction("yes")}>
            <Play fill="currentColor" strokeWidth={0} aria-hidden="true" />
          </button>
          <span aria-hidden="true">Watch</span>
        </div>
      </div>
      <div className="keys" aria-hidden="true">
        <kbd>←</kbd> not tonight <kbd>↑</kbd> seen <kbd>→</kbd> watch <kbd>space</kbd> flip
      </div>
    </>
  );
}
