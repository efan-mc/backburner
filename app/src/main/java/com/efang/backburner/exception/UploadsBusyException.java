package com.efang.backburner.exception;

public class UploadsBusyException extends RuntimeException {
    public UploadsBusyException() {
        super("Too many uploads right now. Try again in a few seconds.");
    }
}
