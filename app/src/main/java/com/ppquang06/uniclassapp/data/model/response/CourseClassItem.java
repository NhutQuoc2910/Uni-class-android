package com.ppquang06.uniclassapp.data.model.response;

import com.google.gson.annotations.SerializedName;

public class CourseClassItem {
    @SerializedName("attendanceSummary")
    private AttendanceSummaryResponse attendanceSummary;

    @SerializedName("semesterId") private String semesterId;
    @SerializedName("semesterStartDate") private String semesterStartDate;
    @SerializedName("semesterEndDate") private String semesterEndDate;
    @SerializedName("maxStudents") private int maxStudents;
    @SerializedName("effectiveVisibility") private String effectiveVisibility;
    @SerializedName("enrollmentOpenAt") private String enrollmentOpenAt;
    @SerializedName("enrollmentCloseAt") private String enrollmentCloseAt;
    @SerializedName("canLeave") private boolean canLeave;

    public AttendanceSummaryResponse getAttendanceSummary() {
        return attendanceSummary;
    }

    public void setAttendanceSummary(AttendanceSummaryResponse attendanceSummary) {
        this.attendanceSummary = attendanceSummary;
    }

    public String getSemesterId() { return semesterId; }
    public String getSemesterStartDate() { return semesterStartDate; }
    public String getSemesterEndDate() { return semesterEndDate; }
    public int getMaxStudents() { return maxStudents; }
    public String getEffectiveVisibility() { return effectiveVisibility; }
    public String getEnrollmentOpenAt() { return enrollmentOpenAt; }
    public String getEnrollmentCloseAt() { return enrollmentCloseAt; }
    public boolean getCanLeave() { return canLeave; }

    @SerializedName("id")
    private String id;

    @SerializedName("code")
    private String code;

    @SerializedName("name")
    private String name;

    @SerializedName("semester")
    private String semester;

    @SerializedName("room")
    private String room;

    @SerializedName("lecturerName")
    private String lecturerName;

    @SerializedName("inviteCode")
    private String inviteCode;

    @SerializedName("status")
    private String status;

    @SerializedName("progress")
    private int progress;

    @SerializedName("enrolledCount")
    private int enrolledCount;

    public CourseClassItem() {}

    public CourseClassItem(String id, String code, String name, String semester, int progress, int enrolledCount) {
        this(id, code, name, semester, null, null, null, "ACTIVE", progress, enrolledCount);
    }

    public CourseClassItem(String id, String code, String name, String semester, String room, String lecturerName, int progress, int enrolledCount) {
        this(id, code, name, semester, room, lecturerName, null, "ACTIVE", progress, enrolledCount);
    }

    public CourseClassItem(String id, String code, String name, String semester, String room, String lecturerName,
                           String inviteCode, String status, int progress, int enrolledCount) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.semester = semester;
        this.room = room;
        this.lecturerName = lecturerName;
        this.inviteCode = inviteCode;
        this.status = status != null ? status : "ACTIVE";
        this.progress = progress;
        this.enrolledCount = enrolledCount;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSemester() {
        return semester;
    }

    public void setSemester(String semester) {
        this.semester = semester;
    }

    public String getRoom() {
        return room;
    }

    public void setRoom(String room) {
        this.room = room;
    }

    public String getLecturerName() {
        return lecturerName;
    }

    public void setLecturerName(String lecturerName) {
        this.lecturerName = lecturerName;
    }

    public String getInviteCode() {
        return inviteCode;
    }

    public void setInviteCode(String inviteCode) {
        this.inviteCode = inviteCode;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getProgress() {
        return progress;
    }

    public void setProgress(int progress) {
        this.progress = progress;
    }

    public int getEnrolledCount() {
        return enrolledCount;
    }

    public void setEnrolledCount(int enrolledCount) {
        this.enrolledCount = enrolledCount;
    }
}
