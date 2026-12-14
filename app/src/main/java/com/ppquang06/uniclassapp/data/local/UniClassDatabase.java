package com.ppquang06.uniclassapp.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.ppquang06.uniclassapp.utils.SessionManager;

import com.ppquang06.uniclassapp.data.local.dao.AssignmentDao;
import com.ppquang06.uniclassapp.data.local.dao.ClassDao;
import com.ppquang06.uniclassapp.data.local.entity.AssignmentEntity;
import com.ppquang06.uniclassapp.data.local.entity.ClassEntity;

import java.io.File;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(entities = {ClassEntity.class, AssignmentEntity.class}, version = 2, exportSchema = false)
public abstract class UniClassDatabase extends RoomDatabase {

    private static final Map<String, WeakReference<UniClassDatabase>> instances = new HashMap<>();

    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `classes` ADD COLUMN `attendanceSummary` TEXT");
        }
    };

    public static final ExecutorService databaseWriteExecutor = Executors.newFixedThreadPool(4);

    public abstract ClassDao classDao();

    public abstract AssignmentDao assignmentDao();

    public static String accountKey(SessionManager.AuthSnapshot auth) {
        if (auth.token == null || auth.token.trim().isEmpty()
                || auth.userId == null || auth.userId.trim().isEmpty()) {
            return null;
        }
        return UUID.nameUUIDFromBytes(auth.userId.getBytes(StandardCharsets.UTF_8)).toString();
    }

    public static synchronized UniClassDatabase getInstance(Context context, String accountKey) {
        if (accountKey == null) return null;
        WeakReference<UniClassDatabase> reference = instances.get(accountKey);
        UniClassDatabase database = reference == null ? null : reference.get();
        if (database == null) {
            File file = new File(context.getNoBackupFilesDir(), "uniclass-offline-" + accountKey + ".db");
            database = Room.databaseBuilder(context.getApplicationContext(), UniClassDatabase.class, file.getAbsolutePath())
                    .addMigrations(MIGRATION_1_2)
                    .build();
            instances.put(accountKey, new WeakReference<>(database));
        }
        return database;
    }
}
