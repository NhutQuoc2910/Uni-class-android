package com.ppquang06.uniclassapp.data.local;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.data.model.response.AttendanceSummaryResponse;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

@RunWith(AndroidJUnit4.class)
public class AttendanceCacheMigrationTest {
    @Test public void migrationKeepsOldRowsAndStoresTheNewAttendanceSummary() {
        Context context = ApplicationProvider.getApplicationContext();
        String account = UUID.randomUUID().toString();
        File file = new File(context.getNoBackupFilesDir(), "uniclass-offline-" + account + ".db");
        try {
            try (SQLiteDatabase legacy = SQLiteDatabase.openOrCreateDatabase(file, null)) {
                legacy.execSQL("CREATE TABLE classes (id TEXT NOT NULL PRIMARY KEY, code TEXT, name TEXT,"
                        + " semester TEXT, room TEXT, lecturerName TEXT, inviteCode TEXT, status TEXT,"
                        + " progress INTEGER NOT NULL, enrolledCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL)");
                legacy.execSQL("CREATE TABLE assignments (id TEXT NOT NULL PRIMARY KEY, classId TEXT,"
                        + " className TEXT, title TEXT, description TEXT, dueDate TEXT, attachmentUrl TEXT,"
                        + " submitted INTEGER NOT NULL, score REAL, feedback TEXT, updatedAt INTEGER NOT NULL)");
                legacy.execSQL("CREATE INDEX index_assignments_classId ON assignments (classId)");
                legacy.execSQL("INSERT INTO classes (id, name, progress, enrolledCount, updatedAt)"
                        + " VALUES ('course', 'Lớp đã lưu', 80, 20, 7)");
                legacy.execSQL("INSERT INTO assignments (id, classId, title, submitted, score, updatedAt)"
                        + " VALUES ('assignment', 'course', 'Bài đã lưu', 1, 8.5, 7)");
                legacy.setVersion(1);
            }
            UniClassDatabase database = UniClassDatabase.getInstance(context, account);
            try {
                var course = database.classDao().getClassById("course");
                assertEquals("Lớp đã lưu", course.getName());
                assertEquals(80, course.getProgress());
                assertNull(course.getAttendanceSummary());
                assertEquals(1, database.assignmentDao().getAssignmentsByClass("course").size());

                course.setAttendanceSummary(new Gson().fromJson(
                        "{\"presentCount\":4,\"expectedCount\":7,\"rate\":57.1}", AttendanceSummaryResponse.class));
                database.classDao().insertClass(course);
                var saved = database.classDao().getClassById("course").getAttendanceSummary();
                assertEquals(Long.valueOf(7), saved.getExpectedCount());
                assertEquals(Double.valueOf(57.1), saved.getRate());
            } finally {
                database.close();
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file);
        }
    }
}
