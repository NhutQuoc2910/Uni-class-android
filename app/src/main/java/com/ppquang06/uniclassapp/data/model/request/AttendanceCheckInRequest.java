package com.ppquang06.uniclassapp.data.model.request;

import com.google.gson.annotations.SerializedName;

public final class AttendanceCheckInRequest {
    @SerializedName("sessionId") private final String sessionId;
    @SerializedName("deviceId") private final String deviceId;
    @SerializedName("location") private final AttendanceLocationRequest location;

    public AttendanceCheckInRequest(String sessionId, String deviceId, AttendanceLocationRequest location) {
        this.sessionId = sessionId;
        this.deviceId = deviceId;
        this.location = location;
    }
}
