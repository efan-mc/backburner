package com.efang.tonightsreel.exception;

public class SampleDisabledException extends RuntimeException {
    public SampleDisabledException() {
        super("There's no sample list on this server");
    }
}
