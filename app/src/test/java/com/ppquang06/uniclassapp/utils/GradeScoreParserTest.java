package com.ppquang06.uniclassapp.utils;
import org.junit.Test;
import static org.junit.Assert.*;
public class GradeScoreParserTest {
    @Test public void acceptsVietnameseAndEnglishDecimals() {
        assertEquals(8.5, GradeScoreParser.parse("8.5"), 0);
        assertEquals(8.5, GradeScoreParser.parse("8,5"), 0);
        assertEquals(10.0, GradeScoreParser.parse("10"), 0);
        assertEquals(0.0, GradeScoreParser.parse("0"), 0);
    }
    @Test public void rejectsInvalidScores() {
        for (String input : new String[]{"", "10.1", "-1", "NaN", "8,5.2", "8e0"}) assertNull(GradeScoreParser.parse(input));
    }
}
