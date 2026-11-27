import type { Card, Namespace, NamespaceContribution, Profile } from "../types";

// Dev-only fixture. Overviews and taglines are written for this mock, not taken from TMDB.

interface Seed {
  id: number;
  title: string;
  year: number;
  runtime: number | null;
  director: string | null;
  cast: string[];
  tagline: string | null;
  overview: string | null;
  genres: string[];
  tmdb: number;
  crowd: number;
  ns: [Namespace, number, [string, number][]][];
  added: string;
}

const SEEDS: Seed[] = [
  { id: 107, title: "Snatch", year: 2000, runtime: 104, director: "Guy Ritchie", cast: ["Jason Statham", "Brad Pitt", "Benicio del Toro"], tagline: "One diamond. Too many hands.", overview: "A stolen stone drags boxing promoters, bookies, a gangster and some very poor robbers into one long, loud collision across London.", genres: ["Crime", "Comedy"], tmdb: 7.8, crowd: 3.8, ns: [["KEYWORD", 0.3, [["heist", 0.6], ["hitman", 0.5], ["gangster", 0.2]]], ["DIRECTOR", 0.2, [["Guy Ritchie", 0.7]]], ["GENRE", -0.1, [["Crime", 0.2], ["Comedy", -0.4]]]], added: "2024-03-02" },
  { id: 8321, title: "In Bruges", year: 2008, runtime: 107, director: "Martin McDonagh", cast: ["Colin Farrell", "Brendan Gleeson", "Ralph Fiennes"], tagline: "Lie low. Look at the churches.", overview: "Two hitmen hide out in a picture-postcard Belgian town after a job goes wrong, and wait for a phone call neither of them wants.", genres: ["Comedy", "Crime", "Drama"], tmdb: 7.5, crowd: 3.7, ns: [["KEYWORD", 0.4, [["hitman", 0.5], ["guilt", 0.4], ["dark comedy", 0.3]]], ["DIRECTOR", 0.2, [["Martin McDonagh", 0.5]]], ["GENRE", 0, [["Drama", 0.1], ["Comedy", -0.4]]]], added: "2023-11-18" },
  { id: 473033, title: "Uncut Gems", year: 2019, runtime: 135, director: "Josh & Benny Safdie", cast: ["Adam Sandler", "Julia Fox", "LaKeith Stanfield"], tagline: "Double or nothing, every hour.", overview: "A jeweller who owes everyone bets everything on one rare opal, and keeps doubling down while the walls close in.", genres: ["Crime", "Drama", "Thriller"], tmdb: 7.1, crowd: 3.5, ns: [["KEYWORD", 0.5, [["addiction", 0.8], ["gambling", 0.6], ["new york", 0.2]]], ["DIRECTOR", 0.3, [["Josh & Benny Safdie", 0.7]]], ["GENRE", 0.1, [["Thriller", 0.2], ["Crime", 0.2]]]], added: "2025-01-09" },
  { id: 290250, title: "The Nice Guys", year: 2016, runtime: 116, director: "Shane Black", cast: ["Ryan Gosling", "Russell Crowe", "Angourie Rice"], tagline: "Two wrong men for the job.", overview: "A hired enforcer and a hopeless private eye stumble through 1970s Los Angeles looking for a missing girl.", genres: ["Action", "Comedy", "Crime"], tmdb: 7.1, crowd: 3.6, ns: [["KEYWORD", 0.3, [["buddy cop", 0.4], ["private eye", 0.3], ["1970s", 0.1]]], ["DIRECTOR", 0.1, [["Shane Black", 0.2]]], ["GENRE", -0.1, [["Crime", 0.2], ["Comedy", -0.4]]]], added: "2024-08-21" },
  { id: 949, title: "Heat", year: 1995, runtime: 170, director: "Michael Mann", cast: ["Al Pacino", "Robert De Niro", "Val Kilmer"], tagline: "Two professionals. One city.", overview: "A meticulous thief and the detective chasing him circle each other across the city, each a mirror of the other.", genres: ["Crime", "Drama", "Action"], tmdb: 7.9, crowd: 3.9, ns: [["KEYWORD", 0.3, [["heist", 0.6], ["neo-noir", 0.5], ["los angeles", 0.1]]], ["DIRECTOR", 0.1, [["Michael Mann", 0.3]]], ["GENRE", 0.1, [["Crime", 0.2], ["Drama", 0.1]]]], added: "2022-06-30" },
  { id: 916224, title: "Suzume", year: 2022, runtime: 122, director: "Makoto Shinkai", cast: ["Nanoka Hara", "Hokuto Matsumura"], tagline: "Every door left open lets something through.", overview: "A teenager travels across Japan shutting mysterious doors before the disasters behind them can get out.", genres: ["Animation", "Adventure", "Fantasy"], tmdb: 7.9, crowd: 3.9, ns: [["KEYWORD", 0.1, [["grief", 0.3], ["road trip", 0.2], ["anime", 0.1]]], ["DIRECTOR", 0.1, [["Makoto Shinkai", 0.2]]], ["GENRE", -0.1, [["Animation", 0.1], ["Fantasy", -0.3]]]], added: "2025-04-12" },
  { id: 64690, title: "Drive", year: 2011, runtime: 100, director: "Nicolas Winding Refn", cast: ["Ryan Gosling", "Carey Mulligan", "Bryan Cranston"], tagline: "He drives. That's all.", overview: "A quiet stunt driver who moonlights as a getaway man gets pulled into a job that turns violent fast.", genres: ["Crime", "Drama", "Thriller"], tmdb: 7.5, crowd: 3.7, ns: [["KEYWORD", 0.3, [["neo-noir", 0.5], ["getaway driver", 0.3], ["synthwave", 0.1]]], ["GENRE", 0.1, [["Thriller", 0.2], ["Drama", 0.1]]]], added: "2023-02-14" },
  { id: 100, title: "Lock, Stock and Two Smoking Barrels", year: 1998, runtime: 107, director: "Guy Ritchie", cast: ["Jason Flemyng", "Dexter Fletcher", "Nick Moran"], tagline: "Four mates, one week, half a million quid.", overview: "Four friends lose a rigged card game and have seven days to find the money, which goes about as well as you'd expect.", genres: ["Comedy", "Crime"], tmdb: 7.5, crowd: 3.7, ns: [["KEYWORD", 0.3, [["heist", 0.6], ["gangster", 0.2], ["card game", 0.2]]], ["DIRECTOR", 0.2, [["Guy Ritchie", 0.7]]], ["GENRE", -0.1, [["Crime", 0.2], ["Comedy", -0.4]]]], added: "2024-10-05" },
  { id: 829, title: "Chinatown", year: 1974, runtime: 130, director: "Roman Polanski", cast: ["Jack Nicholson", "Faye Dunaway", "John Huston"], tagline: "Follow the water.", overview: "A private eye hired for a routine affair case finds a far bigger scheme running under 1930s Los Angeles.", genres: ["Crime", "Drama", "Mystery"], tmdb: 7.9, crowd: 3.9, ns: [["KEYWORD", 0.3, [["neo-noir", 0.5], ["private eye", 0.3]]], ["GENRE", 0.1, [["Mystery", 0.2], ["Crime", 0.2]]]], added: "2019-05-11" },
  { id: 203, title: "Mean Streets", year: 1973, runtime: 112, director: "Martin Scorsese", cast: ["Harvey Keitel", "Robert De Niro"], tagline: null, overview: "A small-time hood in Little Italy tries to square his faith with his work and his reckless best friend.", genres: ["Crime", "Drama"], tmdb: 7.2, crowd: 3.6, ns: [["KEYWORD", 0.3, [["guilt", 0.4], ["gangster", 0.2], ["new york", 0.2]]], ["DIRECTOR", 0.2, [["Martin Scorsese", 0.4]]], ["GENRE", 0.1, [["Crime", 0.2], ["Drama", 0.1]]]], added: "2020-01-23" },
  { id: 11524, title: "Thief", year: 1981, runtime: 123, director: "Michael Mann", cast: ["James Caan", "Tuesday Weld"], tagline: "One last score. He means it this time.", overview: "A professional safecracker plans one final big job so he can finally have an ordinary life.", genres: ["Crime", "Thriller"], tmdb: 7.2, crowd: 3.6, ns: [["KEYWORD", 0.4, [["heist", 0.6], ["neo-noir", 0.5], ["safecracker", 0.2]]], ["DIRECTOR", 0.1, [["Michael Mann", 0.3]]], ["GENRE", 0.1, [["Crime", 0.2], ["Thriller", 0.2]]]], added: "2020-09-02" },
  { id: 9000001, title: "A Very Long Musical Remake", year: 2021, runtime: null, director: null, cast: [], tagline: null, overview: null, genres: ["Music"], tmdb: 6.1, crowd: 3.1, ns: [["KEYWORD", -0.4, [["musical", -0.5], ["remake", -0.4]]], ["GENRE", -0.1, [["Music", -0.3]]]], added: "2021-07-17" },
];

type Because = [string, number | null, number, string[]];

/** Made-up ratings for the mock member, strongest link first. */
const BECAUSE: Record<number, Because[]> = {
  107: [["Lock, Stock and Two Smoking Barrels", 1998, 4.5, ["Guy Ritchie", "heist"]], ["RocknRolla", 2008, 4, ["Guy Ritchie", "gangster"]], ["The Gentlemen", 2019, 4, ["Guy Ritchie"]]],
  8321: [["Seven Psychopaths", 2012, 4, ["Martin McDonagh", "dark comedy"]], ["The Banshees of Inisherin", 2022, 4.5, ["Martin McDonagh", "guilt"]]],
  473033: [["Good Time", 2017, 4.5, ["Josh & Benny Safdie", "new york"]], ["Requiem for a Dream", 2000, 4, ["addiction"]], ["The Gambler", 2014, 3.5, ["gambling"]]],
  290250: [["Kiss Kiss Bang Bang", 2005, 4, ["Shane Black", "private eye"]], ["Inherent Vice", 2014, 3.5, ["private eye", "1970s"]]],
  949: [["Collateral", 2004, 4, ["Michael Mann", "los angeles"]], ["The Town", 2010, 4, ["heist"]], ["Sicario", 2015, 4.5, ["neo-noir"]]],
  916224: [["Your Name.", 2016, 4, ["Makoto Shinkai", "anime"]]],
  64690: [["Nightcrawler", 2014, 4.5, ["neo-noir", "los angeles"]], ["Baby Driver", 2017, 3.5, ["getaway driver"]]],
  100: [["Snatch", 2000, 5, ["Guy Ritchie", "heist"]], ["Layer Cake", 2004, 4, ["gangster"]]],
  829: [["L.A. Confidential", 1997, 4.5, ["neo-noir", "los angeles"]], ["The Long Goodbye", 1973, 4, ["private eye"]]],
  203: [["Goodfellas", 1990, 5, ["Martin Scorsese", "gangster"]], ["Taxi Driver", 1976, 4.5, ["Martin Scorsese", "new york"]], ["The Irishman", 2019, 4, ["Martin Scorsese", "guilt"]]],
  11524: [["Heat", 1995, 4.5, ["Michael Mann", "heist"]], ["Collateral", 2004, 4, ["Michael Mann", "neo-noir"]]],
  9000001: [],
};

// Real TMDB paths for the films the cache had, the rest keep the gradient fallback
const ART: Record<number, [string, string]> = {
  100: ["/6pJB2t3MbQUy9m5pFIBHXLqnqNd.jpg", "/qQz3DeR9PxrMBtVGMnH3EqvMlVU.jpg"],
  107: ["/kIBMvdZ3qLUycHLbT6IFs7UtaCq.jpg", "/32V4uHVRU2fbDsQl1dsYsZm3uba.jpg"],
  949: ["/umSVjVdbVwtx5ryCA2QXL44Durm.jpg", "/uI22JkEMediWyiRqhllNqeeGtW0.jpg"],
  8321: ["/vz3Vd6nfq9YZrVvyYx5RHFaYKV3.jpg", "/dtGxDOcFssdUUTYBr6M6INXTI1e.jpg"],
  64690: ["/602vevIURmpDfzbnv5Ubi6wIkQm.jpg", "/hoyAALgfmjMEK7O1wZ4r8wT91RP.jpg"],
  473033: ["/6XN1vxHc7kUSqNWtaQKN45J5x2v.jpg", "/eGljNfNCrPhFYG2RXXmmE0OKu5.jpg"],
};

function toCard(s: Seed): Card {
  const namespaces: NamespaceContribution[] = s.ns.map(([namespace, value, tags]) => ({
    namespace,
    value,
    tags: tags.map(([tag, v]) => ({ tag, value: v })),
  }));
  const taste = Math.round(namespaces.reduce((a, n) => a + n.value, 0) * 10) / 10;
  const topTags = namespaces
    .flatMap((n) => n.tags.map((t) => ({ tag: t.tag, w: (n.value * t.value) / n.tags.length })))
    .filter((t) => t.w > 0)
    .sort((a, b) => b.w - a.w)
    .slice(0, 3)
    .map((t) => t.tag);
  return {
    tmdbId: s.id,
    title: s.title,
    year: s.year,
    runtimeMinutes: s.runtime,
    director: s.director,
    cast: s.cast,
    tagline: s.tagline,
    overview: s.overview,
    genres: s.genres,
    posterPath: ART[s.id]?.[0] ?? null,
    backdropPath: ART[s.id]?.[1] ?? null,
    tmdbRating: s.tmdb,
    crowd: s.crowd,
    taste,
    predicted: Math.round((s.crowd + taste) * 10) / 10,
    namespaces,
    topTags,
    dateAdded: s.added,
    becauseYouRated: (BECAUSE[s.id] ?? []).map(([title, year, rating, tags]) => ({ title, year, rating, tags })),
  };
}

export const FILMS: Card[] = SEEDS.map(toCard);

export const PROFILE: Profile = {
  watchlist: 312,
  rated: 579,
  matched: 304,
  higher: [
    { namespace: "KEYWORD", tag: "drugs/addiction", value: 0.8 },
    { namespace: "DIRECTOR", tag: "Guy Ritchie", value: 0.7 },
    { namespace: "DIRECTOR", tag: "Josh & Benny Safdie", value: 0.7 },
    { namespace: "KEYWORD", tag: "heist", value: 0.6 },
    { namespace: "KEYWORD", tag: "neo-noir", value: 0.5 },
  ],
  lower: [
    { namespace: "KEYWORD", tag: "dceu", value: -0.9 },
    { namespace: "KEYWORD", tag: "superhero", value: -0.6 },
    { namespace: "KEYWORD", tag: "musical", value: -0.5 },
    { namespace: "KEYWORD", tag: "remake", value: -0.4 },
    { namespace: "GENRE", tag: "Comedy", value: -0.4 },
  ],
  unmatched: [
    { title: "Zzqx Not A Real Film", year: 1999 },
    { title: "Shorts Programme 3", year: 2021 },
    { title: "Untitled Festival Short", year: 2023 },
    { title: "Home Movie (Director's Cut)", year: null },
    { title: "Mystery Screening #12", year: 2018 },
    { title: "Retrospective Reel B", year: 2020 },
    { title: "Episode 4", year: 2016 },
    { title: "Unknown Title", year: 2011 },
  ],
};
