package com.ppquang06.uniclassapp.utils;
import org.junit.Test;
import static org.junit.Assert.*;
public class OriginalFileNameTest {
 @Test public void utf8HeaderPreservesDisplayName() { assertEquals("Bài tập + 1.pdf", StoredFileDownloader.originalDisplayName("inline; filename*=UTF-8''B%C3%A0i%20t%E1%BA%ADp%20+%201.pdf", "fallback.pdf")); }
 @Test public void unsafeHeaderFallsBack() { assertEquals("safe.pdf", StoredFileDownloader.originalDisplayName("inline; filename*=UTF-8''..%2Fsecret.pdf", "safe.pdf")); }
}
