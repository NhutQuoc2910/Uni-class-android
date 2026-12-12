package com.ppquang06.uniclassapp.data.model.response;

import com.google.gson.annotations.SerializedName;

import java.util.Collections;
import java.util.List;

public class LiveAttendanceSessionResponse {
    @SerializedName("sessionId") private String sessionId;
    @SerializedName("classCode") private String classCode;
    @SerializedName("className") private String className;
    @SerializedName("room") private String room;
    @SerializedName("status") private String status;
    @SerializedName("scheduledEndAt") private String scheduledEndAt;
    @SerializedName("revision") private long revision;
    @SerializedName("totalStudents") private int totalStudents;
    @SerializedName("presentCount") private int presentCount;
    @SerializedName("absentCount") private int absentCount;
    @SerializedName("pendingCount") private int pendingCount;
    @SerializedName("attendees") private List<AttendeeItem> attendees;

    public String getSessionId() { return sessionId; }
    public String getClassCode() { return classCode; }
    public String getClassName() { return className; }
    public String getRoom() { return room; }
    public String getStatus() { return status; }
    public String getScheduledEndAt() { return scheduledEndAt; }
    public long getRevision() { return revision; }
    public int getTotalStudents() { return totalStudents; }
    public int getPresentCount() { return presentCount; }
    public int getAbsentCount() { return absentCount; }
    public int getPendingCount() { return pendingCount; }
    public List<AttendeeItem> getAttendees() {
        return attendees == null ? Collections.emptyList() : attendees;
    }

    public static class AttendeeItem {
        @SerializedName("studentId") private String studentId;
        @SerializedName("studentName") private String studentName;
        @SerializedName("studentCode") private String studentCode;
        @SerializedName("avatarInitial") private String avatarInitial;
        @SerializedName("status") private String status;
        @SerializedName("source") private String source;
        @SerializedName("scannedAt") private String scannedAt;

        public AttendeeItem(String studentId, String studentName, String studentCode,
                            String avatarInitial, String status, String scannedAt) {
            this.studentId = studentId;
            this.studentName = studentName;
            this.studentCode = studentCode;
            this.avatarInitial = avatarInitial;
            this.status = status;
            this.scannedAt = scannedAt;
        }

        public String getStudentId() { return studentId; }
        public String getStudentName() { return studentName; }
        public String getStudentCode() { return studentCode; }
        public String getAvatarInitial() { return avatarInitial; }
        public String getStatus() { return status; }
        public String getSource() { return source; }
        public String getScannedAt() { return scannedAt; }
    }
}
