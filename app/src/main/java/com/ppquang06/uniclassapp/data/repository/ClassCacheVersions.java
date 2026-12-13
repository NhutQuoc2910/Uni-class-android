package com.ppquang06.uniclassapp.data.repository;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.ppquang06.uniclassapp.data.model.response.AssignmentItem;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.HomeSummaryResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/** Serializes roster writes and publishes lock-free validity checks for cache readers. */
final class ClassCacheVersions {
    private static final String FILE_NAME = "uniclass_offline_state";
    private static final Gson GSON = new Gson();
    private static final Map<Object, ClassCacheVersions> stores = new WeakHashMap<>();

    static ClassCacheVersions forStore(@Nullable Object dao) {
        return forStore(dao, null, null);
    }

    static synchronized ClassCacheVersions forStore(@Nullable Object dao, @Nullable Context context,
                                                    @Nullable String accountKey) {
        if (dao == null) return new ClassCacheVersions(null, null);
        return stores.computeIfAbsent(dao, ignored -> new ClassCacheVersions(
                context == null ? null : context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE), accountKey));
    }

    private final Map<String, Long> classVersions = new ConcurrentHashMap<>();
    private volatile long membershipVersion;
    private volatile long homeVersion;
    private Set<String> activeRoster;
    private final SharedPreferences state;
    private final String exclusionsKey;
    private final String homeKey;
    private volatile Set<String> excludedClasses;
    private final Set<String> pendingLeaves = new HashSet<>();
    private volatile HomeSummaryResponse homeSummary;

    private ClassCacheVersions(@Nullable SharedPreferences state, @Nullable String accountKey) {
        this.state = state;
        exclusionsKey = "left-" + accountKey;
        homeKey = "home-" + accountKey;
        excludedClasses = state == null ? Collections.emptySet()
                : new HashSet<>(state.getStringSet(exclusionsKey, Collections.emptySet()));
        if (state != null) {
            try {
                homeSummary = GSON.fromJson(state.getString(homeKey, null), HomeSummaryResponse.class);
            } catch (JsonParseException invalidCache) {
                homeSummary = new HomeSummaryResponse();
            }
        }
    }

    long snapshot(@Nullable String classId) {
        return classId == null ? membershipVersion : classVersions.getOrDefault(classId, 0L);
    }

    long homeSnapshot() {
        return homeVersion;
    }

    synchronized void membershipChanged(String classId) {
        classVersions.put(classId, membershipVersion + 1);
        membershipVersion++;
        homeVersion++;
    }

    boolean excludes(String classId) {
        return excludedClasses.contains(classId);
    }

    boolean hasExclusions() {
        return !excludedClasses.isEmpty();
    }

    synchronized void beginLeave(String classId) throws IOException {
        if (pendingLeaves.contains(classId)) throw new IOException("Đang xử lý yêu cầu rời lớp");
        exclude(classId);
        pendingLeaves.add(classId);
        membershipChanged(classId);
    }

    synchronized void endLeave(String classId) {
        pendingLeaves.remove(classId);
    }

    private void exclude(String classId) throws IOException {
        Set<String> excluded = new HashSet<>(excludedClasses);
        if (excluded.add(classId)) {
            persistExclusions(excluded);
        }
    }

    synchronized void allow(String classId) throws IOException {
        Set<String> excluded = new HashSet<>(excludedClasses);
        if (excluded.remove(classId)) {
            persistExclusions(excluded);
        }
    }

    private void persistExclusions(Set<String> excluded) throws IOException {
        if (state != null && !state.edit().putStringSet(exclusionsKey, excluded).commit()) {
            throw new IOException("Không thể lưu trạng thái dữ liệu ngoại tuyến");
        }
        excludedClasses = excluded;
    }

    synchronized void reconcileRoster(List<CourseClassItem> courses) throws IOException {
        Set<String> members = new HashSet<>();
        Set<String> active = new HashSet<>();
        for (CourseClassItem course : courses) {
            if (course == null || course.getId() == null) continue;
            members.add(course.getId());
            if (!"ARCHIVED".equalsIgnoreCase(course.getStatus())) active.add(course.getId());
        }
        if (!active.equals(activeRoster)) {
            activeRoster = active;
            homeVersion++;
        }

        HomeSummaryResponse summary = homeSummary;
        // A read while leave is in flight cannot retire its marker or permanently trim Home.
        boolean homeReconciled = summary == null
                || saveHomeSummary(filterHome(summary, id -> active.contains(id) || pendingLeaves.contains(id), false));
        Set<String> excluded = new HashSet<>(excludedClasses);
        if (excluded.removeIf(id -> !pendingLeaves.contains(id) && (members.contains(id) || homeReconciled))) {
            persistExclusions(excluded);
            homeVersion++;
        }
    }

    HomeSummaryResponse visibleHome(HomeSummaryResponse summary) {
        return filterHome(summary, id -> !excludes(id), hasExclusions());
    }

    private static HomeSummaryResponse filterHome(HomeSummaryResponse source, Predicate<String> isVisible,
                                                  boolean dropUnkeyed) {
        List<CourseClassItem> courses = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        List<CourseClassItem> sourceCourses = source.getCourses() == null ? Collections.emptyList() : source.getCourses();
        List<AssignmentItem> sourceAssignments = source.getDueSoonAssignments() == null
                ? Collections.emptyList() : source.getDueSoonAssignments();
        for (CourseClassItem course : sourceCourses) {
            if (course != null && course.getId() != null && isVisible.test(course.getId())) {
                courses.add(course);
                ids.add(course.getId());
            }
        }
        List<AssignmentItem> assignments = new ArrayList<>();
        boolean dropAmbiguous = dropUnkeyed || courses.size() != sourceCourses.size();
        for (AssignmentItem item : sourceAssignments) {
            if (item == null) continue;
            if (item.getClassId() == null ? !dropAmbiguous : ids.contains(item.getClassId())) {
                assignments.add(item);
            }
        }
        HomeSummaryResponse visible = new HomeSummaryResponse();
        visible.setCourses(courses);
        visible.setDueSoonAssignments(assignments);
        visible.setActiveCoursesCount(courses.size() == sourceCourses.size()
                ? source.getActiveCoursesCount() : courses.size());
        visible.setPendingAssignmentsCount(assignments.size() == sourceAssignments.size()
                ? source.getPendingAssignmentsCount() : assignments.size());
        visible.setAttendanceRate(courses.size() == sourceCourses.size() ? source.getAttendanceRate() : 0);
        return visible;
    }

    @Nullable
    HomeSummaryResponse homeSummary() {
        return homeSummary;
    }

    boolean saveHomeSummary(HomeSummaryResponse summary) {
        homeSummary = summary;
        return state == null || state.edit().putString(homeKey, GSON.toJson(summary)).commit();
    }
}
