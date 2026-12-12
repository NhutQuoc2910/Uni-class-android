package com.ppquang06.uniclassapp.data.model.request;

import com.google.gson.annotations.SerializedName;

public final class AttendanceLocationRequest {
    @SerializedName("latitude") private final double latitude;
    @SerializedName("longitude") private final double longitude;
    @SerializedName("accuracyMeters") private final double accuracyMeters;
    @SerializedName("isMock") private final boolean mock;
    @SerializedName("ageMillis") private final long ageMillis;

    public AttendanceLocationRequest(double latitude, double longitude, double accuracyMeters,
                                     boolean mock, long ageMillis) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyMeters = accuracyMeters;
        this.mock = mock;
        this.ageMillis = ageMillis;
    }

    public double getAccuracyMeters() {
        return accuracyMeters;
    }
}
