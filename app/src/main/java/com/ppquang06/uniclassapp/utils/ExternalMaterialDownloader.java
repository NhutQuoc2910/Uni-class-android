package com.ppquang06.uniclassapp.utils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSink;
import okio.BufferedSource;
import okio.Okio;

final class ExternalMaterialDownloader {
    private static final int MAX_REDIRECTS = 5;
    private static final String BINARY = "application/octet-stream";
    private static final Pattern BASIC_FILENAME =
            Pattern.compile("(?:^|;)\\s*filename\\s*=\\s*(?:\"([^\"]*)\"|([^;]*))", Pattern.CASE_INSENSITIVE);
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build();

    private ExternalMaterialDownloader() {}

    static Result fetch(HttpUrl url, File directory) throws IOException {
        return fetch(CLIENT, url, directory);
    }

    static Result fetch(Call.Factory client, HttpUrl url, File directory) throws IOException {
        if (!withoutCredentials(url)) throw new IOException("Invalid material link");
        if (!url.isHttps()) return Result.link(url);

        HttpUrl current = url;
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            Request request = new Request.Builder().url(current).build();
            try (Response response = client.newCall(request).execute()) {
                if (response.isRedirect()) {
                    String location = response.header("Location");
                    HttpUrl next = location == null ? null : current.resolve(location);
                    if (next == null || !next.isHttps() || !withoutCredentials(next)) return Result.link(url);
                    current = next;
                    continue;
                }
                if (response.code() == 401 || response.code() == 403) return Result.link(url);
                if (!response.isSuccessful() || response.body() == null) {
                    throw new IOException("Material download failed with HTTP " + response.code());
                }

                ResponseBody body = response.body();
                MediaType type = body.contentType();
                String mime = type == null ? BINARY : type.type() + "/" + type.subtype();
                String disposition = response.header("Content-Disposition", "");
                boolean attachment = disposition.trim().toLowerCase(Locale.ROOT).startsWith("attachment");
                if (mime.equals("text/html") || mime.equals("application/xhtml+xml")
                        || (!attachment && !isFileType(mime))) {
                    return Result.link(url);
                }
                if (body.contentLength() > UriFileMultipartHelper.MAX_FILE_SIZE) throw new FileTooLargeException();
                if (looksLikeHtml(body.source())) return Result.link(url);
                String name = displayName(disposition, current, mime);
                File file = cache(body, directory, name);
                return new Result(file, name, mime, null);
            }
        }
        return Result.link(url);
    }

    private static boolean withoutCredentials(HttpUrl url) {
        return url.username().isEmpty() && url.password().isEmpty();
    }

    private static boolean isFileType(String mime) {
        return mime.startsWith("image/") || mime.startsWith("audio/") || mime.startsWith("video/")
                || mime.equals("text/plain") || mime.equals("text/csv")
                || (mime.startsWith("application/") && !mime.equals("application/json")
                && !mime.endsWith("+json"));
    }

    private static boolean looksLikeHtml(BufferedSource source) throws IOException {
        BufferedSource peek = source.peek();
        peek.request(512);
        int size = (int) Math.min(peek.getBuffer().size(), 512);
        String prefix = new String(peek.readByteArray(size), StandardCharsets.UTF_8)
                .replace("\ufeff", "").stripLeading().toLowerCase(Locale.ROOT);
        return prefix.startsWith("<!doctype html") || prefix.startsWith("<html")
                || prefix.startsWith("<head") || prefix.startsWith("<body");
    }

    private static String displayName(String disposition, HttpUrl url, String mime) {
        String fromPath = url.pathSegments().get(url.pathSize() - 1);
        if (!validName(fromPath)) fromPath = "tai-lieu";
        Matcher basic = BASIC_FILENAME.matcher(disposition);
        String fallback = fromPath;
        if (basic.find()) {
            String name = basic.group(1) != null ? basic.group(1) : basic.group(2).trim();
            if (validName(name)) fallback = name;
        }
        String name = StoredFileDownloader.originalDisplayName(disposition, fallback);
        if (name.lastIndexOf('.') <= 0) {
            if (mime.equals("application/pdf")) return name + ".pdf";
            if (mime.equals("image/jpeg")) return name + ".jpg";
            if (mime.startsWith("image/") && mime.substring(6).matches("[a-z0-9]{2,8}")) {
                return name + "." + mime.substring(6);
            }
        }
        return name;
    }

    private static boolean validName(String name) {
        return !name.isBlank() && !name.equals(".") && !name.equals("..") && !name.contains("/")
                && !name.contains("\\") && name.chars().noneMatch(Character::isISOControl);
    }

    private static File cache(ResponseBody body, File directory, String name) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Could not cache the downloaded material");
        }
        int dot = name.lastIndexOf('.');
        String suffix = dot > 0 ? name.substring(dot) : ".bin";
        if (!suffix.matches("\\.[a-zA-Z0-9]{1,16}")) suffix = ".bin";

        File file = File.createTempFile("material-", suffix, directory);
        try {
            try (BufferedSink sink = Okio.buffer(Okio.sink(file))) {
                long total = 0;
                BufferedSource source = body.source();
                while (!source.exhausted()) {
                    long count = source.getBuffer().size();
                    total += count;
                    if (total > UriFileMultipartHelper.MAX_FILE_SIZE) throw new FileTooLargeException();
                    sink.write(source.getBuffer(), count);
                }
            }
            return file;
        } catch (IOException | RuntimeException e) {
            StoredFileDownloader.deleteCacheFile(file);
            throw e;
        }
    }

    static final class Result {
        final File file;
        final String displayName;
        final String mimeType;
        final HttpUrl link;

        private Result(File file, String displayName, String mimeType, HttpUrl link) {
            this.file = file;
            this.displayName = displayName;
            this.mimeType = mimeType;
            this.link = link;
        }

        private static Result link(HttpUrl url) {
            return new Result(null, null, null, url);
        }

        boolean canPreview() {
            return file != null && (mimeType.equals("application/pdf") || mimeType.startsWith("image/")
                    && !mimeType.equals("image/svg+xml") || mimeType.equals("text/plain"));
        }
    }

    static final class FileTooLargeException extends IOException {}
}
