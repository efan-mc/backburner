package com.efang.backburner.exception;

import java.util.UUID;

public class FilmNotOnListException extends RuntimeException {
    public FilmNotOnListException(UUID member, int tmdbId) {
        super("Film " + tmdbId + " isn't on the list of member " + member);
    }
}