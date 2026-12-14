package com.ppquang06.uniclassapp.utils;

/** Accept dot and comma decimal separators independent of device locale. */
public final class GradeScoreParser {
    private GradeScoreParser() {}
    public static Double parse(String input) {
        if (input == null) return null;
        String text = input.trim().replace(',', '.');
        if (!text.matches("[0-9]+(?:\\.[0-9]+)?")) return null;
        try {
            double value = Double.parseDouble(text);
            return value >= 0 && value <= 10 && Double.isFinite(value) ? value : null;
        } catch (NumberFormatException ex) { return null; }
    }
}
