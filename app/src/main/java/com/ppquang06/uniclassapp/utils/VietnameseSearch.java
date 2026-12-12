package com.ppquang06.uniclassapp.utils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class VietnameseSearch {
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    private VietnameseSearch() {}

    public static String normalize(String text) {
        String lowercase = text == null ? "" : text.toLowerCase(Locale.ROOT).replace('đ', 'd');
        return DIACRITICS.matcher(Normalizer.normalize(lowercase, Normalizer.Form.NFD)).replaceAll("");
    }
}
