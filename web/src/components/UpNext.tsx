import { stars } from "../lib/format";
import type { Verdict } from "../picks/reducer";
import type { Card, Mode } from "../types";
import { Poster } from "./Poster";
import { upNextWindow } from "../picks/upNext";

interface Props {
  mode: Mode;
  dealt: Card[];
  topId: number | null;
  verdicts: Record<number, Verdict>;
}

const LABEL: Partial<Record<Verdict, { text: string; bg: string }>> = {
  pass: { text: "Not tonight", bg: "rgba(210,96,79,.85)" },
  seen: { text: "Seen", bg: "rgba(120,112,100,.9)" },
};

export function UpNext({ mode, dealt, topId, verdicts }: Props) {
  const rest = upNextWindow(dealt, topId, verdicts);
  return (
    <section className="more" aria-labelledby="upnext-h">
      <div className="sh">
        <h2 id="upnext-h">{mode === "tonight" ? "Up next in tonight's picks" : "Up next from your backlog"}</h2>
        <span>Dealt from your top 24, so the order shifts each time</span>
      </div>
      {rest.length === 0 ? (
        <p className="sh" style={{ color: "var(--color-faint)", fontSize: 13 }}>
          Nothing else in this round.
        </p>
      ) : (
        <ul className="strip" style={{ listStyle: "none", margin: 0, padding: 0 }}>
          {rest.map((c) => {
            const v = verdicts[c.tmdbId];
            const lbl = v ? LABEL[v] : undefined;
            return (
              <li key={c.tmdbId} className={`mini${v ? " gone" : ""}`}>
                <Poster tmdbId={c.tmdbId} posterPath={c.posterPath} size="w342" className="absolute inset-0" />
                {lbl && (
                  <span className="lbl" style={{ background: lbl.bg }}>
                    {lbl.text}
                  </span>
                )}
                <div className="t">{c.title}</div>
                <div className="s">{stars(c.predicted)}</div>
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
