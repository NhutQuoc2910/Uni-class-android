package com.ppquang06.uniclassapp.data.model.request;

import com.google.gson.annotations.SerializedName;

public final class RequestChangePasswordOtpRequest {
    @SerializedName("currentPassword")
    private final String currentPassword;

    public RequestChangePasswordOtpRequest(String currentPassword) {
        this.currentPassword = currentPassword;
    }
}
