package com.ppquang06.uniclassapp.data.repository;

import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Coordinates class cache writes across the class list, class detail and home repositories. */
final class ClassCacheVersions {
    private static final Map<Object, ClassCacheVersions> stores = new WeakHashMap<>();

    static synchronized ClassCacheVersions forStore(@Nullable Object dao) {
        return dao == null ? new ClassCacheVersions() : stores.computeIfAbsent(dao, ignored -> new ClassCacheVersions());
    }

    private final Map<String, Long> classVersions = new HashMap<>();
    private long membershipVersion;

    synchronized long snapshot(@Nullable String classId) {
        return classId == null ? membershipVersion : classVersions.getOrDefault(classId, 0L);
    }

    synchronized void membershipChanged(String classId) {
        classVersions.put(classId, ++membershipVersion);
    }
}
