package com.ppquang06.uniclassapp.ui.lecturer.assignments;

import java.util.HashMap;
import java.util.Map;

/** Keeps unsaved input apart from the refreshed server review versions. */
public final class GradingEdits {
    private final Map<String, Map<String, Edit>> byAssignment = new HashMap<>();

    public void put(String assignmentId, String studentId, String score, String feedback) {
        byAssignment.computeIfAbsent(assignmentId, id -> new HashMap<>())
                .put(studentId, new Edit(score, feedback));
    }

    public Edit get(String assignmentId, String studentId) {
        var edits = byAssignment.get(assignmentId);
        return edits == null ? null : edits.get(studentId);
    }

    void clear(String assignmentId, String studentId) {
        var edits = byAssignment.get(assignmentId);
        if (edits != null) edits.remove(studentId);
    }

    public static final class Edit {
        public final String score;
        public final String feedback;

        private Edit(String score, String feedback) {
            this.score = score;
            this.feedback = feedback;
        }
    }
}
