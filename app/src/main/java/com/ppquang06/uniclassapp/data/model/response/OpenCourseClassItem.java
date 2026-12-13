package com.ppquang06.uniclassapp.data.model.response;

import com.google.gson.annotations.SerializedName;

public class OpenCourseClassItem {
    @SerializedName("id") private String id;
    @SerializedName("code") private String code;
    @SerializedName("name") private String name;
    @SerializedName("semesterId") private String semesterId;
    @SerializedName("semester") private String semester;
    @SerializedName("room") private String room;
    @SerializedName("lecturerName") private String lecturerName;
    @SerializedName("enrolledCount") private int enrolledCount;
    @SerializedName("maxStudents") private int maxStudents;
    @SerializedName("full") private boolean full;
    @SerializedName("enrolled") private boolean enrolled;
    @SerializedName("enrollmentOpenAt") private String enrollmentOpenAt;
    @SerializedName("enrollmentCloseAt") private String enrollmentCloseAt;
    @SerializedName("visibilityOverride") private String visibilityOverride;
    @SerializedName("scheduleSummary") private String scheduleSummary;

    public String getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getSemesterId() { return semesterId; }
    public String getSemester() { return semester; }
    public String getRoom() { return room; }
    public String getLecturerName() { return lecturerName; }
    public int getEnrolledCount() { return enrolledCount; }
    public int getMaxStudents() { return maxStudents; }
    public boolean isFull() { return full; }
    public boolean isEnrolled() { return enrolled; }
    public String getEnrollmentOpenAt() { return enrollmentOpenAt; }
    public String getEnrollmentCloseAt() { return enrollmentCloseAt; }
    public String getVisibilityOverride() { return visibilityOverride; }
    public String getScheduleSummary() { return scheduleSummary; }

    public OpenCourseClassItem withEnrollment(int count) {
        OpenCourseClassItem result = new OpenCourseClassItem();
        result.id = id;
        result.code = code;
        result.name = name;
        result.semesterId = semesterId;
        result.semester = semester;
        result.room = room;
        result.lecturerName = lecturerName;
        result.enrolledCount = count;
        result.maxStudents = maxStudents;
        result.full = count >= maxStudents;
        result.enrolled = true;
        result.enrollmentOpenAt = enrollmentOpenAt;
        result.enrollmentCloseAt = enrollmentCloseAt;
        result.visibilityOverride = visibilityOverride;
        result.scheduleSummary = scheduleSummary;
        return result;
    }
}
