package com.ppquang06.uniclassapp.ui.common.profile;

import com.ppquang06.uniclassapp.data.model.response.ChangePasswordOtpResponse;

final class PasswordOtpChallenge {
    private final String maskedEmail;
    private final long resendAt;
    private long expiresAt;

    PasswordOtpChallenge(ChangePasswordOtpResponse response, long now) {
        maskedEmail = response.getMaskedEmail();
        resendAt = now + response.getResendAfterSeconds() * 1000L;
        expiresAt = now + response.getExpiresInSeconds() * 1000L;
    }

    String getMaskedEmail() {
        return maskedEmail;
    }

    long resendSecondsLeft(long now) {
        return (Math.max(0, resendAt - now) + 999) / 1000;
    }

    long expiryMillisLeft(long now) {
        return Math.max(0, expiresAt - now);
    }

    boolean isExpired(long now) {
        return expiryMillisLeft(now) == 0;
    }

    void invalidate() {
        expiresAt = 0;
    }
}
