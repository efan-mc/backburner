import { useState } from "react";
import type { Profile } from "../types";

export function ListPanel({ profile }: { profile: Profile | null }) {
  const [all, setAll] = useState(false);
  const unmatched = profile?.unmatched ?? [];
  const shown = all ? unmatched : unmatched.slice(0, 3);
  const hidden = unmatched.length - shown.length;
  return (
    <div className="panel">
      <h2>Your list</h2>
      <div className="sub">Matched against TMDB</div>
      <div className="stats">
        <div className="stat">
          <small>Watchlist</small>
          <b>{profile?.watchlist ?? "–"}</b>
        </div>
        <div className="stat">
          <small>Matched</small>
          <b>{profile?.matched ?? "–"}</b>
        </div>
        <div className="stat">
          <small>Rated</small>
          <b>{profile?.rated ?? "–"}</b>
        </div>
      </div>
      {unmatched.length > 0 && (
        <>
          <div className="sub" style={{ margin: "4px 0 6px" }}>
            Couldn't match {unmatched.length === 1 ? "this one" : `these ${unmatched.length}`}
          </div>
          {shown.map((u, i) => (
            <div className="um" key={`${u.title}-${u.year ?? ""}-${i}`}>
              <span>{u.title}</span>
              <span>{u.year ?? ""}</span>
            </div>
          ))}
          {hidden > 0 && (
            <div className="um">
              <button type="button" onClick={() => setAll(true)}>
                + {hidden} more
              </button>
              <span />
            </div>
          )}
        </>
      )}
    </div>
  );
}
