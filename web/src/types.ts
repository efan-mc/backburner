export type Mode = "tonight" | "backlog";
export type Signal = "NORMAL" | "COLD_START" | "LOW_SIGNAL";
export type Namespace = "GENRE" | "KEYWORD" | "DIRECTOR";

export interface UploadResponse {
  memberId: string;
  /** Only sent when the member is created; absent on a re-upload. */
  editToken?: string;
  watchlist: number;
  rated: number;
  watched: number;
  skippedRows: number;
  skipped: string[];
  missingFiles: string[];
  queued: number;
}

export interface SampleResponse {
  memberId: string;
  sample: true;
}

export interface Jobs {
  total: number;
  matched: number;
  failed: number;
  pending: number;
  done: boolean;
  posters: string[];
}

export interface TagValue {
  tag: string;
  value: number;
}

export interface NamespaceContribution {
  namespace: Namespace;
  value: number;
  tags: TagValue[];
}

export interface RatedLink {
  title: string;
  year: number | null;
  /** The member's own star rating, 0.5–5. */
  rating: number;
  /** Up to 2 tags it shares with the card. */
  tags: string[];
}

export interface Card {
  tmdbId: number;
  title: string;
  year: number | null;
  runtimeMinutes: number | null;
  director: string | null;
  cast: string[];
  tagline: string | null;
  overview: string | null;
  genres: string[];
  posterPath: string | null;
  backdropPath: string | null;
  tmdbRating: number;
  crowd: number;
  taste: number;
  predicted: number;
  namespaces: NamespaceContribution[];
  topTags: string[];
  /** ISO date, "YYYY-MM-DD". */
  dateAdded: string;
  /** Up to 3 rated films sharing this card's strongest tags, strongest first. Always present. */
  becauseYouRated: RatedLink[];
}

export interface PicksResponse {
  mode: Mode;
  signal: Signal;
  cards: Card[];
}

export interface ProfileTag {
  namespace: Namespace;
  tag: string;
  value: number;
}

export interface Profile {
  watchlist: number;
  rated: number;
  matched: number;
  higher: ProfileTag[];
  lower: ProfileTag[];
  unmatched: { title: string; year: number | null }[];
}
