package com.ppquang06.uniclassapp.data.model.request;

import com.google.gson.annotations.SerializedName;

public final class UpdateAttendanceStatusRequest {
    @SerializedName("status") private final String status;

    public UpdateAttendanceStatusRequest(String status) {
        this.status = status;
    }
}
