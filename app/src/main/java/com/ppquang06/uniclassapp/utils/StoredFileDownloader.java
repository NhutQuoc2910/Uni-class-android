package com.ppquang06.uniclassapp.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.ApiClient;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSink;
import okio.Okio;

public final class StoredFileDownloader {

    private static final String CACHE_DIRECTORY = "storage-downloads";
    private static final long CACHE_MAX_AGE = TimeUnit.DAYS.toMillis(1);
    private static final Set<String> STORAGE_FOLDERS = Set.of("materials", "assignments", "submissions", "avatars");
    private static final ExecutorService FILE_EXECUTOR = Executors.newFixedThreadPool(2);

    private StoredFileDownloader() {}

    public static boolean hasFile(@Nullable String fileUrl) {
        return fileUrl != null && !fileUrl.trim().isEmpty() && !"graded-by-lecturer".equals(fileUrl.trim());
    }

    public static void open(Fragment fragment, @Nullable String fileUrl, @Nullable Runnable refreshAccess) {
        HttpUrl api = HttpUrl.get(Constants.BASE_URL);
        HttpUrl file = hasFile(fileUrl)
                ? HttpUrl.parse(UriFileMultipartHelper.resolveFullFileUrl(fileUrl, api.toString()))
                : null;
        if (file == null) {
            showMessage(fragment, R.string.no_file_attached);
            return;
        }
        if (!isStoredFile(api, file)) {
            openExternal(fragment, file);
            return;
        }

        Context context = fragment.requireContext().getApplicationContext();
        Lifecycle lifecycle = fragment.getViewLifecycleOwner().getLifecycle();
        Handler main = new Handler(Looper.getMainLooper());
        FILE_EXECUTOR.execute(() -> {
            try {
                Uri uri = fetch(context, fileUrl);
                main.post(() -> {
                    if (!lifecycle.getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) return;
                    String mimeType = context.getContentResolver().getType(uri);
                    Intent viewFile = new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, mimeType)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    launchViewer(fragment, viewFile);
                });
            } catch (HttpStatusException e) {
                main.post(() -> {
                    if (!lifecycle.getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) return;
                    boolean unavailable = e.status == 403 || e.status == 404;
                    showMessage(fragment, unavailable ? R.string.file_access_unavailable : R.string.file_open_failed);
                    if (unavailable && refreshAccess != null) refreshAccess.run();
                });
            } catch (IOException | IllegalArgumentException e) {
                main.post(() -> {
                    if (lifecycle.getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) {
                        showMessage(fragment, R.string.file_open_failed);
                    }
                });
            }
        });
    }

    private static void openExternal(Fragment fragment, HttpUrl url) {
        Context context = fragment.requireContext().getApplicationContext();
        Lifecycle lifecycle = fragment.getViewLifecycleOwner().getLifecycle();
        Handler main = new Handler(Looper.getMainLooper());
        runFileTask(() -> {
            try {
                ExternalMaterialDownloader.Result result = ExternalMaterialDownloader.fetch(url, cacheDirectory(context));
                main.post(() -> {
                    if (lifecycle.getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) {
                        ExternalMaterialActions.show(fragment, result);
                    }
                });
            } catch (IOException | IllegalArgumentException e) {
                int error = e instanceof ExternalMaterialDownloader.FileTooLargeException
                        ? R.string.material_download_too_large : R.string.file_open_failed;
                main.post(() -> {
                    if (lifecycle.getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) showMessage(fragment, error);
                });
            }
        });
    }

    static File cacheDirectory(Context context) {
        return new File(context.getCacheDir(), CACHE_DIRECTORY);
    }

    static void runFileTask(Runnable task) {
        FILE_EXECUTOR.execute(task);
    }

    @WorkerThread
    public static Uri fetch(Context context, String fileUrl) throws IOException {
        HttpUrl api = HttpUrl.get(Constants.BASE_URL);
        HttpUrl file = HttpUrl.parse(UriFileMultipartHelper.resolveFullFileUrl(fileUrl, api.toString()));
        File directory = cacheDirectory(context);
        String[] displayName = new String[1];
        File downloaded = download(ApiClient.getStorageClient(context), api, file, directory, displayName);
        String authority = context.getPackageName() + ".storagefiles";
        try {
            return FileProvider.getUriForFile(context, authority, downloaded, displayName[0] == null ? file.pathSegments().get(5) : displayName[0]);
        } catch (IllegalArgumentException e) {
            deleteCacheFile(downloaded);
            throw e;
        }
    }

    @WorkerThread
    static File download(Call.Factory authenticatedClient, HttpUrl api, @Nullable HttpUrl file, File directory)
            throws IOException {
        return download(authenticatedClient, api, file, directory, null);
    }

    private static File download(Call.Factory authenticatedClient, HttpUrl api, @Nullable HttpUrl file,
                                 File directory, @Nullable String[] displayName) throws IOException {
        if (file == null || !isStoredFile(api, file)) {
            throw new IllegalArgumentException("Expected a same-origin storage URL");
        }

        Request request = new Request.Builder().url(file).header("Accept", "*/*").build();
        try (Response response = authenticatedClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new HttpStatusException(response.code());
            }
            ResponseBody body = response.body();
            if (body == null || (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory())) {
                throw new IOException("Could not cache the downloaded file");
            }
            String filename = file.pathSegments().get(5);
            if (displayName != null) displayName[0] = originalDisplayName(response.header("Content-Disposition"), filename);
            int dot = filename.lastIndexOf('.');
            String suffix = dot >= 0 ? filename.substring(dot) : "";
            if (!suffix.matches("\\.[A-Za-z0-9]{1,16}")) suffix = ".bin";

            File downloaded = File.createTempFile("uniclass-", suffix, directory);
            try {
                try (BufferedSink sink = Okio.buffer(Okio.sink(downloaded))) {
                    sink.writeAll(body.source());
                }
                return downloaded;
            } catch (IOException | RuntimeException e) {
                deleteCacheFile(downloaded);
                throw e;
            }
        }
    }

    static String originalDisplayName(@Nullable String header, String fallback) {
        if (header == null) return fallback;
        java.util.regex.Matcher encoded = java.util.regex.Pattern.compile("(?i)(?:^|;)\\s*filename\\*=UTF-8''([^;]+)").matcher(header);
        if (!encoded.find()) return fallback;
        try {
            String name = java.net.URLDecoder.decode(encoded.group(1).replace("+", "%2B"), "UTF-8");
            if (name.isBlank() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\")
                    || name.chars().anyMatch(Character::isISOControl)) return fallback;
            return name;
        } catch (Exception invalid) { return fallback; }
    }

    public static void cleanExpired(Context context) {
        File directory = cacheDirectory(context);
        FILE_EXECUTOR.execute(() -> {
            long cutoff = System.currentTimeMillis() - CACHE_MAX_AGE;
            File[] expired = directory.listFiles(file -> file.isFile() && file.lastModified() < cutoff);
            if (expired == null) return;
            for (File file : expired) deleteCacheFile(file);
        });
    }

    private static boolean isStoredFile(HttpUrl api, HttpUrl file) {
        if (!api.scheme().equals(file.scheme()) || !api.host().equals(file.host()) || api.port() != file.port()) {
            return false;
        }
        if (!file.username().isEmpty() || !file.password().isEmpty()) return false;
        List<String> segments = file.pathSegments();
        return segments.size() == 6
                && segments.subList(0, 4).equals(List.of("api", "v1", "storage", "files"))
                && STORAGE_FOLDERS.contains(segments.get(4))
                && segments.get(5).matches("[^/\\\\\\p{Cntrl}]+");
    }

    private static void launchViewer(Fragment fragment, Intent intent) {
        try {
            fragment.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            showMessage(fragment, R.string.file_open_failed);
        }
    }

    static void showMessage(Fragment fragment, int message) {
        if (fragment.isAdded()) {
            android.widget.Toast.makeText(fragment.requireContext(), message, android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    static void deleteCacheFile(File file) {
        if (!file.delete() && file.exists()) {
            Log.w("StoredFileDownloader", "Could not delete a temporary download");
        }
    }

    private static final class HttpStatusException extends IOException {
        private final int status;

        private HttpStatusException(int status) {
            super("File download failed with HTTP " + status);
            this.status = status;
        }
    }
}
