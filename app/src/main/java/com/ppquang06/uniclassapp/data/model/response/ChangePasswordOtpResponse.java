package com.ppquang06.uniclassapp.data.model.response;

import com.google.gson.annotations.SerializedName;

public final class ChangePasswordOtpResponse {
    @SerializedName("expiresInSeconds")
    private int expiresInSeconds;

    @SerializedName("resendAfterSeconds")
    private int resendAfterSeconds;

    @SerializedName("maskedEmail")
    private String maskedEmail;

    public int getExpiresInSeconds() {
        return expiresInSeconds;
    }

    public int getResendAfterSeconds() {
        return resendAfterSeconds;
    }

    public String getMaskedEmail() {
        return maskedEmail;
    }
}
