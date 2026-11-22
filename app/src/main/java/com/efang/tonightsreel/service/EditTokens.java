package com.efang.tonightsreel.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/*
    Share link is the member id so editing needs its own token.
    256 random bits so SHA-256 is enough, bcrypt is for guessable passwords
 */
final class EditTokens {

    private static final SecureRandom RANDOM = new SecureRandom();

    private EditTokens() {}

    static String generate() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // Constant-time compare
    static boolean matches(String token, byte[] hash) {
        return token != null && MessageDigest.isEqual(hash(token), hash);
    }
}
