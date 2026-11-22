package com.efang.tonightsreel.exception;

import java.util.UUID;

public class MemberNotFoundException extends RuntimeException {
    public MemberNotFoundException(UUID memberid) {
        super("Could not find member " + memberid + ". Links expire after 30 days after the last visit.");
    }
}
