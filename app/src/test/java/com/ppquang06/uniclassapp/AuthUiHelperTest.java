package com.ppquang06.uniclassapp;

import static org.junit.Assert.*;

import com.ppquang06.uniclassapp.utils.AuthUiHelper;

import org.junit.Test;

public class AuthUiHelperTest {

    @Test
    public void testPasswordValidationRules() {
        assertFalse(AuthUiHelper.hasMinLength("Aa1!"));
        assertTrue(AuthUiHelper.hasMinLength("Aa1!5678"));

        assertFalse(AuthUiHelper.hasUppercase("uniclass2026!"));
        assertTrue(AuthUiHelper.hasUppercase("Uniclass2026!"));

        assertFalse(AuthUiHelper.hasLowercase("UNICLASS2026!"));
        assertTrue(AuthUiHelper.hasLowercase("UniClass2026!"));

        assertFalse(AuthUiHelper.hasDigit("UniClass!"));
        assertTrue(AuthUiHelper.hasDigit("UniClass2026!"));

        assertFalse(AuthUiHelper.hasSpecialChar("UniClass2026"));
        assertTrue(AuthUiHelper.hasSpecialChar("UniClass2026@"));

        assertTrue(AuthUiHelper.isPasswordValid("UniClass2026@"));
        assertFalse(AuthUiHelper.isPasswordValid("uniclass2026@")); // missing uppercase
        assertFalse(AuthUiHelper.isPasswordValid("UniClass@")); // length < 8
    }

    @Test
    public void testPasswordMatch() {
        assertTrue(AuthUiHelper.doPasswordsMatch("Secret123!", "Secret123!"));
        assertFalse(AuthUiHelper.doPasswordsMatch("Secret123!", "Secret123"));
        assertFalse(AuthUiHelper.doPasswordsMatch(null, "Secret123!"));
    }

    @Test
    public void testExtractSixDigits() {
        assertEquals("849201", AuthUiHelper.extractSixDigits("849201"));
        assertEquals("849201", AuthUiHelper.extractSixDigits("Mã xác thực của bạn là: 849201."));
        assertEquals("123456", AuthUiHelper.extractSixDigits("[123456] UniClass OTP"));
        assertNull(AuthUiHelper.extractSixDigits("12345"));
        assertNull(AuthUiHelper.extractSixDigits(null));
    }

    @Test
    public void testOtpCooldownReuse() {
        long now = 100_000L;
        long sentAt = 70_000L; // 30s ago
        long cooldown = 60_000L;

        // Same email within 60s -> should reuse
        assertTrue(AuthUiHelper.shouldReuseActiveOtpCooldown("user@uniclass.app", "user@uniclass.app", now, sentAt, cooldown));
        assertEquals(30, AuthUiHelper.getRemainingCooldownSeconds(now, sentAt, cooldown));

        // Different email -> do not reuse
        assertFalse(AuthUiHelper.shouldReuseActiveOtpCooldown("new@uniclass.app", "user@uniclass.app", now, sentAt, cooldown));

        // Expired -> do not reuse
        long expiredSentAt = 30_000L; // 70s ago
        assertFalse(AuthUiHelper.shouldReuseActiveOtpCooldown("user@uniclass.app", "user@uniclass.app", now, expiredSentAt, cooldown));
        assertEquals(0, AuthUiHelper.getRemainingCooldownSeconds(now, expiredSentAt, cooldown));
    }

    @Test
    public void testOtpCooldownReuseWithRegistrationSignature() {
        long sentAt = 70_000L;
        long now = sentAt + 29_000L;
        long cooldown = AuthUiHelper.OTP_COOLDOWN_MS;

        String sig1 = AuthUiHelper.buildRegistrationSignature(
                "user@uniclass.app", "Nguyen Van A", "0901234567", "Pass@1234", "ROLE_STUDENT", "major-a");
        String sigSame = AuthUiHelper.buildRegistrationSignature(
                " USER@uniclass.app ", "Nguyen Van A", "0901234567", "Pass@1234", "ROLE_STUDENT", "major-a");
        String sigPasswordChanged = AuthUiHelper.buildRegistrationSignature(
                "user@uniclass.app", "Nguyen Van A", "0901234567", "NewPass@1234", "ROLE_STUDENT", "major-a");

        String changedUnit = AuthUiHelper.buildRegistrationSignature(
                "user@uniclass.app", "Nguyen Van A", "0901234567", "Pass@1234", "ROLE_STUDENT", "major-b");
        assertFalse(AuthUiHelper.shouldReuseActiveOtpCooldownForSignature(changedUnit, sig1, now, sentAt, cooldown));

        assertTrue(AuthUiHelper.shouldReuseActiveOtpCooldownForSignature(sigSame, sig1, now, sentAt, cooldown));
        assertEquals(1, AuthUiHelper.getRemainingCooldownSeconds(now, sentAt, cooldown));
        assertFalse(AuthUiHelper.shouldReuseActiveOtpCooldownForSignature(
                sigSame, sig1, sentAt + 30_000L, sentAt, cooldown));
        assertFalse(AuthUiHelper.shouldReuseActiveOtpCooldownForSignature(sigPasswordChanged, sig1, now, sentAt, cooldown));
    }
}
