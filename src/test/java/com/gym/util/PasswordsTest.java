package com.gym.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Round-trip, strict-parsing and benchmark coverage for {@link Passwords}. */
class PasswordsTest {

    @Test
    void hashVerifiesAndWrongPasswordIsRefused() {
        String stored = Passwords.hash("correct horse".toCharArray());
        assertTrue(stored.startsWith("pbkdf2$"));
        assertTrue(Passwords.verify("correct horse".toCharArray(), stored));
        assertFalse(Passwords.verify("wrong".toCharArray(), stored));
    }

    @Test
    void hashesAreSaltedPerCall() {
        String first = Passwords.hash("same".toCharArray());
        String second = Passwords.hash("same".toCharArray());
        assertNotEquals(first, second);
        assertTrue(Passwords.verify("same".toCharArray(), first));
        assertTrue(Passwords.verify("same".toCharArray(), second));
    }

    @Test
    void malformedRecordsNeverAuthenticate() {
        char[] pw = "x".toCharArray();
        assertFalse(Passwords.verify(pw, null));
        assertFalse(Passwords.verify(null, "pbkdf2$1$AA$BB"));
        assertFalse(Passwords.verify(pw, "plaintext"));
        assertFalse(Passwords.verify(pw, "pbkdf2$"));
        assertFalse(Passwords.verify(pw, "pbkdf2$notanumber$AA$BB"));
        assertFalse(Passwords.verify(pw, "pbkdf2$-5$AA$BB"));
        assertFalse(Passwords.verify(pw, "pbkdf2$10$!!notbase64!!$BB"));
        assertFalse(Passwords.verify(pw, "pbkdf2$10$AA$"));
        assertFalse(Passwords.verify(pw, "pbkdf2$10$$AA"));
        assertFalse(Passwords.verify(pw, "other$10$AA$BB"));
        assertFalse(Passwords.verify(pw, "pbkdf2$10$AA$BB$extra"));
    }

    @Test
    void isHashedDistinguishesFormats() {
        assertTrue(Passwords.isHashed(Passwords.hash("x".toCharArray())));
        assertFalse(Passwords.isHashed("admin123"));
        assertFalse(Passwords.isHashed(null));
    }

    @Test
    void benchmarkOneHash() {
        long start = System.nanoTime();
        Passwords.hash("benchmark".toCharArray());
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println("[PasswordsTest] PBKDF2-HMAC-SHA256 x600,000 took " + ms + " ms");
        assertTrue(ms < 10_000, "hashing must stay interactive");
    }
}
