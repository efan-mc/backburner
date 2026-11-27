import type { Card } from "../types";

export function makeCard(tmdbId: number, over: Partial<Card> = {}): Card {
  return {
    tmdbId,
    title: `Film ${tmdbId}`,
    year: 2000,
    runtimeMinutes: 104,
    director: "Guy Ritchie",
    cast: ["Jason Statham", "Brad Pitt"],
    tagline: "A tagline.",
    overview: "An overview.",
    genres: ["Crime", "Comedy"],
    posterPath: null,
    backdropPath: null,
    tmdbRating: 7.8,
    crowd: 3.8,
    taste: 0.4,
    predicted: 4.2,
    namespaces: [
      { namespace: "GENRE", value: -0.1, tags: [{ tag: "Comedy", value: -0.4 }] },
      { namespace: "KEYWORD", value: 0.3, tags: [{ tag: "heist", value: 0.6 }, { tag: "hitman", value: 0.5 }] },
      { namespace: "DIRECTOR", value: 0.2, tags: [{ tag: "Guy Ritchie", value: 0.7 }] },
    ],
    topTags: ["heist", "hitman", "Guy Ritchie"],
    dateAdded: "2020-01-01",
    becauseYouRated: [
      { title: "Lock, Stock and Two Smoking Barrels", year: 1998, rating: 4.5, tags: ["Guy Ritchie", "heist"] },
      { title: "RocknRolla", year: 2008, rating: 4, tags: ["gangster"] },
      { title: "The Gentlemen", year: 2019, rating: 3.5, tags: [] },
    ],
    ...over,
  };
}

export const cards = (...ids: number[]) => ids.map((id) => makeCard(id));
