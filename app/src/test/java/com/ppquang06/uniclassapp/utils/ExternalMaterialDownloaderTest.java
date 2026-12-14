package com.ppquang06.uniclassapp.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.Okio;
import okio.Source;
import okio.Timeout;

import static org.junit.Assert.*;

public class ExternalMaterialDownloaderTest {
    @Rule public TemporaryFolder files = new TemporaryFolder();

    @Test public void readsPdfAcrossHttpsRedirectWithoutCredentialsAndPreservesUnicodeName() throws IOException {
        List<String> addresses = new ArrayList<>();
        ExternalMaterialDownloader.Result result = fetch("/share", chain -> {
            addresses.add(chain.request().url().toString());
            assertNull(chain.request().header("Authorization"));
            assertNull(chain.request().header("Cookie"));
            if (addresses.size() == 1) return reply(chain, 302, null)
                    .header("Location", "https://cdn.example.test/doc").build();
            return reply(chain, 200, body("application/pdf", "%PDF-test"))
                    .header("Content-Disposition", "attachment; filename*=UTF-8''B%C3%A0i%20t%E1%BA%ADp.pdf").build();
        });
        assertEquals(List.of("https://example.test/share", "https://cdn.example.test/doc"), addresses);
        assertEquals("Bài tập.pdf", result.displayName);
        assertEquals("application/pdf", result.mimeType);
        assertTrue(result.canPreview());
        assertEquals("%PDF-test", Files.readString(result.file.toPath()));
    }

    @Test public void htmlEvenAtPdfAddressAndAuthFailuresRequireOpeningLink() throws IOException {
        for (int status : new int[]{200, 401, 403}) {
            ExternalMaterialDownloader.Result result = fetch("/doc.pdf", chain ->
                    reply(chain, status, body("text/html", "<html>Sign in</html>")).build());
            assertNull(result.file);
            assertEquals("https://example.test/doc.pdf", result.link.toString());
        }
        assertEquals(0, files.getRoot().list().length);
    }

    @Test public void neverFollowsRedirectToHttp() throws IOException {
        List<String> addresses = new ArrayList<>();
        ExternalMaterialDownloader.Result result = fetch("/doc", chain -> {
            addresses.add(chain.request().url().toString());
            return reply(chain, 302, null).header("Location", "http://cdn.example.test/file").build();
        });
        assertEquals(List.of("https://example.test/doc"), addresses);
        assertNull(result.file);
        assertEquals("https://example.test/doc", result.link.toString());
    }

    @Test public void unsupportedMimeIsDownloadableWithoutPreview() throws IOException {
        ExternalMaterialDownloader.Result result = fetch("/project", chain ->
                reply(chain, 200, body("application/octet-stream", "file"))
                        .header("Content-Disposition", "attachment; filename=\"project.custom\"").build());
        assertEquals("project.custom", result.displayName);
        assertNotNull(result.file);
        assertFalse(result.canPreview());
    }

    @Test public void rejectsAdvertisedAndStreamedOversizeAndCleansPartialFile() throws IOException {
        for (long headerSize : new long[]{UriFileMultipartHelper.MAX_FILE_SIZE + 1, -1}) {
            ResponseBody body = new ResponseBody() {
                long remaining = UriFileMultipartHelper.MAX_FILE_SIZE + 1;
                final BufferedSource content = Okio.buffer(new Source() {
                    @Override public long read(Buffer sink, long amount) {
                        if (remaining == 0) return -1;
                        int count = (int) Math.min(amount, remaining);
                        sink.write(new byte[count]);
                        remaining -= count;
                        return count;
                    }
                    @Override public Timeout timeout() { return Timeout.NONE; }
                    @Override public void close() { }
                });
                @Override public MediaType contentType() { return MediaType.get("application/pdf"); }
                @Override public long contentLength() { return headerSize; }
                @Override public BufferedSource source() { return content; }
            };
            assertThrows(ExternalMaterialDownloader.FileTooLargeException.class,
                    () -> fetch("/large.pdf", chain -> reply(chain, 200, body).build()));
            assertEquals(0, files.getRoot().list().length);
        }
    }

    private ExternalMaterialDownloader.Result fetch(String path, Interceptor responses) throws IOException {
        OkHttpClient client = new OkHttpClient.Builder().followRedirects(false).addInterceptor(responses).build();
        File directory = files.getRoot();
        return ExternalMaterialDownloader.fetch(client, HttpUrl.get("https://example.test" + path), directory);
    }

    private static Response.Builder reply(Interceptor.Chain chain, int code, ResponseBody body) {
        return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("Fixture")
                .body(body == null ? ResponseBody.create(null, new byte[0]) : body);
    }

    private static ResponseBody body(String type, String content) {
        return ResponseBody.create(MediaType.get(type), content);
    }
}
