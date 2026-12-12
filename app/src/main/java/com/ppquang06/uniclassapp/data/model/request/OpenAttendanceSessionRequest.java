package com.ppquang06.uniclassapp.data.model.request;

import com.google.gson.annotations.SerializedName;

public final class OpenAttendanceSessionRequest {
    @SerializedName("occurrenceKey") private final String occurrenceKey;
    @SerializedName("location") private final AttendanceLocationRequest location;

    public OpenAttendanceSessionRequest(String occurrenceKey, AttendanceLocationRequest location) {
        this.occurrenceKey = occurrenceKey;
        this.location = location;
    }
}
