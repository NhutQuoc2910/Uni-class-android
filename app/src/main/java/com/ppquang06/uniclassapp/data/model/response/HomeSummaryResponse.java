package com.ppquang06.uniclassapp.data.model.response;

import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.List;

public class HomeSummaryResponse {
    @SerializedName("attendanceSummary")
    private AttendanceSummaryResponse attendanceSummary;

    @SerializedName("activeCoursesCount")
    private int activeCoursesCount;

    @SerializedName("pendingAssignmentsCount")
    private int pendingAssignmentsCount;

    @SerializedName("attendanceRate")
    private int attendanceRate;

    @SerializedName("courses")
    private List<CourseClassItem> courses = new ArrayList<>();

    @SerializedName("dueSoonAssignments")
    private List<AssignmentItem> dueSoonAssignments = new ArrayList<>();

    public AttendanceSummaryResponse getAttendanceSummary() {
        return attendanceSummary;
    }

    public void setAttendanceSummary(AttendanceSummaryResponse attendanceSummary) {
        this.attendanceSummary = attendanceSummary;
    }

    public HomeSummaryResponse() {}

    public int getActiveCoursesCount() {
        return activeCoursesCount;
    }

    public void setActiveCoursesCount(int activeCoursesCount) {
        this.activeCoursesCount = activeCoursesCount;
    }

    public int getPendingAssignmentsCount() {
        return pendingAssignmentsCount;
    }

    public void setPendingAssignmentsCount(int pendingAssignmentsCount) {
        this.pendingAssignmentsCount = pendingAssignmentsCount;
    }

    public int getAttendanceRate() {
        return attendanceRate;
    }

    public void setAttendanceRate(int attendanceRate) {
        this.attendanceRate = attendanceRate;
    }

    public List<CourseClassItem> getCourses() {
        return courses;
    }

    public void setCourses(List<CourseClassItem> courses) {
        this.courses = courses;
    }

    public List<AssignmentItem> getDueSoonAssignments() {
        return dueSoonAssignments;
    }

    public void setDueSoonAssignments(List<AssignmentItem> dueSoonAssignments) {
        this.dueSoonAssignments = dueSoonAssignments;
    }
}
