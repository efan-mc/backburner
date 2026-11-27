import { signed, stars, tone } from "../lib/format";
import { useCountUp } from "../lib/useCountUp";

interface Props {
  predicted: number;
  crowd: number;
  taste: number;
  /** Count up from 0 when the card arrives, only the top card does */
  countUp?: boolean;
}

export function ScoreStrip({ predicted, crowd, taste, countUp = false }: Props) {
  const p = useCountUp(predicted, 450, countUp);
  const c = useCountUp(crowd, 450, countUp);
  const t = useCountUp(taste, 450, countUp);
  return (
    <div className="score">
      <div>
        <small>For you</small>
        <b>{stars(p)}</b>
      </div>
      <div>
        <small>Audience</small>
        <b>{stars(c)}</b>
      </div>
      <div>
        <small>Taste</small>
        <b className={tone(taste)} data-testid="taste-value">
          {signed(t)}
        </b>
      </div>
    </div>
  );
}
