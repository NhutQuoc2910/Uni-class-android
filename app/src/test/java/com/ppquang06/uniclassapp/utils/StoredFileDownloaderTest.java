package com.ppquang06.uniclassapp.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.Okio;
import okio.Source;
import okio.Timeout;

public class StoredFileDownloaderTest {

    private static final HttpUrl API = HttpUrl.get("https://api.example.org/api/v1/");
    private static final String FILE_PATH = "/api/v1/storage/files/materials/report.pdf";

    @Rule
    public TemporaryFolder cache = new TemporaryFolder();

    @Test
    public void externalUrlNeverUsesAuthenticatedDownloader() {
        OkHttpClient authenticatedClient = new OkHttpClient.Builder().addInterceptor(chain -> {
            throw new AssertionError("External link reached the authenticated client");
        }).build();

        for (String link : new String[]{
                "https://cdn.example.org" + FILE_PATH,
                "//cdn.example.org" + FILE_PATH,
                "http://api.example.org" + FILE_PATH,
                "https://api.example.org:8443" + FILE_PATH,
                "https://api.example.org.other.org" + FILE_PATH,
                "/api/v1/classes",
                "/api/v1/storage/files/materials/nested/report.pdf",
                "/api/v1/storage/files/materials/report%2Fprivate.pdf"
        }) {
            assertThrows(IllegalArgumentException.class, () -> StoredFileDownloader.download(
                    authenticatedClient, API, API.resolve(link), cache.getRoot()));
        }
        assertEquals(0, cache.getRoot().list().length);
    }

    @Test
    public void sameOriginDownloadStreamsToPrivateCacheWithFileExtension() throws IOException {
        byte[] pdf = {37, 80, 68, 70};
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertEquals("https://api.example.org" + FILE_PATH, chain.request().url().toString());
            assertEquals("GET", chain.request().method());
            return new Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ResponseBody.create(pdf, MediaType.get("application/pdf")))
                    .build();
        }).build();

        File downloaded = StoredFileDownloader.download(client, API, API.resolve(FILE_PATH), cache.getRoot());

        assertEquals(cache.getRoot(), downloaded.getParentFile());
        assertTrue(downloaded.getName().endsWith(".pdf"));
        assertArrayEquals(pdf, Files.readAllBytes(downloaded.toPath()));
    }

    @Test
    public void interruptedDownloadLeavesNoTemporaryFile() {
        Source interrupted = new Source() {
            private boolean sentFirstChunk;

            @Override
            public long read(Buffer sink, long maxBytes) throws IOException {
                if (sentFirstChunk) throw new IOException("Connection dropped");
                byte[] chunk = new byte[8192];
                sink.write(chunk);
                sentFirstChunk = true;
                return chunk.length;
            }

            @Override
            public Timeout timeout() {
                return Timeout.NONE;
            }

            @Override
            public void close() {}
        };
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain ->
                new Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(ResponseBody.create(Okio.buffer(interrupted), MediaType.get("application/pdf"), 16384))
                        .build()
        ).build();

        assertThrows(IOException.class, () -> StoredFileDownloader.download(
                client, API, API.resolve(FILE_PATH), cache.getRoot()));
        assertEquals(0, cache.getRoot().list().length);
    }
}
