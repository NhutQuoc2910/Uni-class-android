package com.ppquang06.uniclassapp.data.model.response;

import com.google.gson.annotations.SerializedName;

public class AttendanceCheckInResponse {
    @SerializedName("recordId") private String recordId;
    @SerializedName("sessionId") private String sessionId;
    @SerializedName("classCode") private String classCode;
    @SerializedName("className") private String className;
    @SerializedName("room") private String room;
    @SerializedName("lecturerName") private String lecturerName;
    @SerializedName("source") private String source;
    @SerializedName("scannedAt") private String scannedAt;
    @SerializedName("status") private String status;
    @SerializedName("distanceMeters") private Double distanceMeters;

    public String getRecordId() { return recordId; }
    public String getSessionId() { return sessionId; }
    public String getClassCode() { return classCode; }
    public String getClassName() { return className; }
    public String getRoom() { return room; }
    public String getLecturerName() { return lecturerName; }
    public String getSource() { return source; }
    public String getScannedAt() { return scannedAt; }
    public String getStatus() { return status; }
    public Double getDistanceMeters() { return distanceMeters; }
}
