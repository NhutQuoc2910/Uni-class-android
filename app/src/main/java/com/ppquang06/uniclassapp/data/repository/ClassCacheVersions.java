package com.ppquang06.uniclassapp.data.repository;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.ppquang06.uniclassapp.data.model.response.AssignmentItem;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.HomeSummaryResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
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
    private final String requestsKey;
    private final String homeKey;
    private volatile Set<String> excludedClasses;
    private final Set<String> pendingLeaves = new HashSet<>();
    private Map<String, String> leaveRequests = new HashMap<>();
    private final Set<String> resolvingLeaves = new HashSet<>();
    private final Set<String> settledLeaves = new HashSet<>();
    private final Set<String> observedAbsent = new HashSet<>();
    private volatile HomeSummaryResponse homeSummary;

    private ClassCacheVersions(@Nullable SharedPreferences state, @Nullable String accountKey) {
        this.state = state;
        exclusionsKey = "left-" + accountKey;
        requestsKey = "leave-requests-" + accountKey;
        homeKey = "home-" + accountKey;
        excludedClasses = state == null ? Collections.emptySet()
                : new HashSet<>(state.getStringSet(exclusionsKey, Collections.emptySet()));
        if (state != null) {
            try {
                Map<String, String> requests = GSON.fromJson(state.getString(requestsKey, null),
                        new TypeToken<Map<String, String>>() {}.getType());
                if (requests != null) leaveRequests.putAll(requests);
            } catch (JsonParseException invalidCache) {
                // Recover the remaining exclusions as legacy markers.
            }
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

    synchronized void beginLeave(String classId, String requestId) throws IOException {
        if (excludes(classId)) throw new IOException("Vui lòng làm mới danh sách để kiểm tra yêu cầu rời lớp");
        Set<String> excluded = new HashSet<>(excludedClasses);
        excluded.add(classId);
        Map<String, String> requests = new HashMap<>(leaveRequests);
        requests.put(classId, requestId);
        updateLeaves(excluded, requests, Collections.singleton(classId));
        pendingLeaves.add(classId);
    }

    synchronized void endLeave(String classId) {
        pendingLeaves.remove(classId);
    }

    synchronized boolean hasUnresolvedLeave(String classId) {
        return leaveRequests.containsKey(classId) && !settledLeaves.contains(classId);
    }

    synchronized boolean hasUnresolvedLeaves() {
        return leaveRequests.keySet().stream().anyMatch(this::hasUnresolvedLeave);
    }

    synchronized Map<String, String> startLeaveRecovery() {
        Map<String, String> recoverable = new HashMap<>();
        leaveRequests.forEach((classId, requestId) -> {
            if (!pendingLeaves.contains(classId) && hasUnresolvedLeave(classId) && resolvingLeaves.add(requestId)) {
                recoverable.put(classId, requestId);
            }
        });
        return recoverable;
    }

    synchronized boolean finishLeaveRecovery(String classId, String requestId, @Nullable String outcome) {
        resolvingLeaves.remove(requestId);
        if (!requestId.equals(leaveRequests.get(classId))
                || settledLeaves.contains(classId)
                || !("CANCELLED".equals(outcome) || "APPLIED".equals(outcome))) return false;
        settledLeaves.add(classId);
        membershipChanged(classId);
        return true;
    }

    synchronized void confirmLeaveApplied(String classId) {
        settledLeaves.add(classId);
    }

    synchronized void allow(String classId) throws IOException {
        Set<String> excluded = new HashSet<>(excludedClasses);
        if (excluded.remove(classId)) {
            Map<String, String> requests = new HashMap<>(leaveRequests);
            requests.remove(classId);
            updateLeaves(excluded, requests, Collections.singleton(classId));
            settledLeaves.remove(classId);
            observedAbsent.remove(classId);
        }
    }

    private void updateLeaves(Set<String> excluded, Map<String, String> requests,
                              Set<String> invalidatedClasses) throws IOException {
        if (state != null && !state.edit().putStringSet(exclusionsKey, excluded)
                .putString(requestsKey, GSON.toJson(requests)).commit()) {
            throw new IOException("Không thể lưu trạng thái dữ liệu ngoại tuyến");
        }
        invalidatedClasses.forEach(this::membershipChanged);
        leaveRequests = requests;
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
        // An unresolved leave stays excluded. A positive roster read cannot settle that DELETE.
        boolean homeReconciled = summary == null
                || saveHomeSummary(filterHome(summary, id -> active.contains(id) || pendingLeaves.contains(id), false));
        Set<String> retired = new HashSet<>();
        for (String id : excludedClasses) {
            if (pendingLeaves.contains(id)) continue;
            boolean present = members.contains(id);
            if (!present && observedAbsent.add(id)) membershipChanged(id);
            // Settling a keyed leave advances the generation before this roster is requested.
            if ((present && settledLeaves.contains(id)) || (!present && homeReconciled && !hasUnresolvedLeave(id))) {
                retired.add(id);
            }
        }
        if (!retired.isEmpty()) {
            Set<String> excluded = new HashSet<>(excludedClasses);
            excluded.removeAll(retired);
            Map<String, String> requests = new HashMap<>(leaveRequests);
            retired.forEach(requests::remove);
            updateLeaves(excluded, requests, retired);
            retired.forEach(settledLeaves::remove);
            observedAbsent.removeAll(retired);
        }
    }

    synchronized boolean pruneUnavailableClass(String classId) {
        membershipChanged(classId);
        HomeSummaryResponse summary = homeSummary;
        return summary == null || saveHomeSummary(filterHome(summary, id -> !classId.equals(id), false));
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
        if (courses.size() == sourceCourses.size()) {
            visible.setAttendanceRate(source.getAttendanceRate());
            visible.setAttendanceSummary(source.getAttendanceSummary());
        }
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
