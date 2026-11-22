package com.efang.tonightsreel.exception;

public class WrongEditTokenException extends RuntimeException {
    public WrongEditTokenException() {
        super("This link can view the list but not change it. Re-upload from the browser you first uploaded with.");
    }
}
