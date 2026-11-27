import { posterBg, posterUrl } from "../lib/images";
import type { Jobs } from "../types";
import { gridCells } from "../lib/matchGrid";

export function MatchGrid({ jobs }: { jobs: Jobs | null }) {
  const cells = gridCells(jobs);
  let poster = 0;
  return (
    <div className="fill" aria-hidden="true">
      {cells.map((c, i) => {
        if (c === "wait") return <div key={i} />;
        if (c === "x")
          return (
            <div key={i} className="x">
              ?
            </div>
          );
        const path = jobs?.posters[poster++] ?? null;
        const src = posterUrl(path, "w185");
        return (
          <div key={i} className="got" style={src ? undefined : { background: posterBg(i * 131 + 7) }}>
            {src && <img src={src} alt="" loading="lazy" />}
          </div>
        );
      })}
    </div>
  );
}
