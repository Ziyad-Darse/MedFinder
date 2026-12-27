package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medfinder.util.PasswordUtil;
import org.junit.jupiter.api.Test;

class PasswordUtilTest {

    @Test
    void hashPasswordUsesExpectedFormatAndUniqueRandomSalts() {
        String first = PasswordUtil.hashPassword("SecurePass123!");
        String second = PasswordUtil.hashPassword("SecurePass123!");

        String[] parts = first.split("\\$");
        assertEquals(4, parts.length);
        assertEquals("pbkdf2_sha256", parts[0]);
        assertEquals("120000", parts[1]);
        assertNotEquals(first, second, "Same password must produce distinct salted hashes.");
    }

    @Test
    void verifyPasswordAcceptsMatchingPasswordAndRejectsWrongPassword() {
        String hash = PasswordUtil.hashPassword("MedFinder#2026");

        assertTrue(PasswordUtil.verifyPassword("MedFinder#2026", hash));
        assertFalse(PasswordUtil.verifyPassword("medfinder#2026", hash));
        assertFalse(PasswordUtil.verifyPassword("WrongPassword", hash));
    }

    @Test
    void hashPasswordRejectsNullAndBlankPasswords() {
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword(null));
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword(""));
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword("   \t\n"));
    }

    @Test
    void verifyPasswordSafelyRejectsNullBlankAndMalformedHashes() {
        String validHash = PasswordUtil.hashPassword("ValidPass1!");

        assertFalse(PasswordUtil.verifyPassword(null, validHash));
        assertFalse(PasswordUtil.verifyPassword("", validHash));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", null));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", "   "));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", "not-a-valid-hash"));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", "sha256$120000$AAAA$BBBB"));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", "pbkdf2_sha256$0$AAAA$BBBB"));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", "pbkdf2_sha256$-10$AAAA$BBBB"));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", "pbkdf2_sha256$abc$AAAA$BBBB"));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", "pbkdf2_sha256$120000$$BBBB"));
        assertFalse(PasswordUtil.verifyPassword("ValidPass1!", "pbkdf2_sha256$120000$!!!$BBB"));
    }
}
