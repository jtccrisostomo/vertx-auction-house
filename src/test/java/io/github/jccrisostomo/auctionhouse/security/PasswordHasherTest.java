package io.github.jccrisostomo.auctionhouse.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {

    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void hashesPasswordUsingArgon2id() {
        String password = "CorrectHorseBatteryStaple!";

        String encodedHash = hasher.hash(password);

        assertNotEquals(password, encodedHash);
        assertTrue(encodedHash.startsWith("$argon2id$"));
    }

    @Test
    void verifiesCorrectPassword() {
        String password = "SecurePassword123!";

        String encodedHash = hasher.hash(password);

        assertTrue(hasher.matches(password, encodedHash));
    }

    @Test
    void rejectsIncorrectPassword() {
        String encodedHash = hasher.hash("CorrectPassword123!");

        assertFalse(
                hasher.matches("WrongPassword123!", encodedHash)
        );
    }

    @Test
    void generatesDifferentHashesForSamePassword() {
        String password = "SecurePassword123!";

        String firstHash = hasher.hash(password);
        String secondHash = hasher.hash(password);

        assertNotEquals(firstHash, secondHash);

        assertTrue(hasher.matches(password, firstHash));
        assertTrue(hasher.matches(password, secondHash));
    }

    @Test
    void supportsUnicodePasswords() {
        String password = "Mabuhay-日本語-123!";

        String encodedHash = hasher.hash(password);

        assertTrue(hasher.matches(password, encodedHash));
    }
}
