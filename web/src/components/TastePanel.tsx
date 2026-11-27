import { capitalise, signed } from "../lib/format";
import type { Profile, ProfileTag } from "../types";

function TagRows({ tags, cls }: { tags: ProfileTag[]; cls: "pos" | "neg" }) {
  if (tags.length === 0) return <div className="tl"><span style={{ color: "var(--color-faint)" }}>Nothing stands out yet</span></div>;
  return (
    <>
      {tags.slice(0, 5).map((t) => (
        <div className="tl" key={`${t.namespace}:${t.tag}`}>
          <span>{capitalise(t.tag)}</span>
          <b className={cls}>{signed(t.value)}</b>
        </div>
      ))}
    </>
  );
}

export function TastePanel({ profile }: { profile: Profile | null }) {
  return (
    <div className="panel">
      <h2>Your taste against the audience</h2>
      <div className="sub">
        {profile == null
          ? "Loading your taste…"
          : profile.rated === 0
            ? "You haven't rated anything yet, so there's nothing to compare. Rate films on Letterboxd and upload a fresh export."
            : `From your ${profile.rated} ratings. Where you consistently rate above or below what TMDB predicts for you.`}
      </div>
      {profile && profile.rated > 0 && (
        <div className="cols">
          <div>
            <h3 style={{ color: "var(--color-amber)" }}>You rate higher</h3>
            <TagRows tags={profile.higher} cls="pos" />
          </div>
          <div>
            <h3 style={{ color: "var(--color-red)" }}>You rate lower</h3>
            <TagRows tags={profile.lower} cls="neg" />
          </div>
        </div>
      )}
    </div>
  );
}
