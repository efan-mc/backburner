package com.efang.tonightsreel.controller;

final class BearerTokens {

    private BearerTokens() {}

    // "Bearer <token>" to token, anything else is no token
    static String from(String authorization) {
        return authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring("Bearer ".length())
                : null;
    }
}