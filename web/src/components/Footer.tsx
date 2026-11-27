interface Props {
  note?: string;
}

export function Footer({ note }: Props) {
  return (
    <footer className="sitefoot">
      <span>{note}</span>
      <span className="attr">
        <span className="tmdbmark" aria-hidden="true">
          TMDB
        </span>
        <span className="legal">
          <span>This website uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.</span>
          <span>Not affiliated with or endorsed by Letterboxd.</span>
        </span>
      </span>
    </footer>
  );
}
