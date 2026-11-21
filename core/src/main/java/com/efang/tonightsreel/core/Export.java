package com.efang.tonightsreel.core;

import java.util.Optional;

public record Export(LetterboxdCsv.ParseResult<LetterboxdFilm> watchlist,
                     Optional<LetterboxdCsv.ParseResult<RatedFilm>> ratings,
                     Optional<LetterboxdCsv.ParseResult<LetterboxdFilm>> watched) {
}
