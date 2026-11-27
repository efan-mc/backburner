import { useState } from "react";
import { posterBg, posterUrl } from "../lib/images";

interface Props {
  tmdbId: number;
  posterPath: string | null;
  size?: string;
  className?: string;
  title?: string;
}

/** TMDB poster on a flat backing; the film's stable gradient only shows when there's no image to load */
export function Poster({ tmdbId, posterPath, size, className = "poster", title }: Props) {
  const [failed, setFailed] = useState(false);
  const src = posterUrl(posterPath, size);
  return (
    <div className={className} style={{ background: src && !failed ? "#171513" : posterBg(tmdbId) }}>
      {src && !failed && (
        <img src={src} alt={title ? `Poster for ${title}` : ""} loading="lazy" draggable={false} onError={() => setFailed(true)} />
      )}
    </div>
  );
}
