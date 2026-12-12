package com.ppquang06.uniclassapp.utils;

import static com.ppquang06.uniclassapp.utils.HardwareSensorAttendanceHelper.SampleProblem.INACCURATE;
import static com.ppquang06.uniclassapp.utils.HardwareSensorAttendanceHelper.SampleProblem.MOCK;
import static com.ppquang06.uniclassapp.utils.HardwareSensorAttendanceHelper.SampleProblem.UNAVAILABLE;
import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class HardwareSensorAttendanceHelperTest {
    private static final long START = 10_000_000_000L;

    @Test
    public void rejectsSamplesBeforeTapAndStaleSamplesAtSend() {
        assertEquals(UNAVAILABLE, HardwareSensorAttendanceHelper.validateSample(START, START, START - 1, 20, false, 10, 106));
        assertEquals(UNAVAILABLE, HardwareSensorAttendanceHelper.validateSample(START, START + 30_000_000_001L, START, 20, false, 10, 106));
        assertEquals(UNAVAILABLE, HardwareSensorAttendanceHelper.validateSample(START, START, START + 1, 20, false, 10, 106));
    }

    @Test
    public void rejectsMockAndInaccurateFixes() {
        assertEquals(MOCK, HardwareSensorAttendanceHelper.validateSample(START, START, START, 5, true, 10, 106));
        assertEquals(INACCURATE, HardwareSensorAttendanceHelper.validateSample(START, START, START, 51, false, 10, 106));
        assertEquals(INACCURATE, HardwareSensorAttendanceHelper.validateSample(START, START, START, Double.NaN, false, 10, 106));
        assertEquals(UNAVAILABLE, HardwareSensorAttendanceHelper.validateSample(START, START, START, 50, false, 100, 106));
        assertNull(HardwareSensorAttendanceHelper.validateSample(START, START + 30_000_000_000L, START, 50, false, 10, 106));
    }

    @Test
    public void lateCallbackFromCancelledAttemptCannotAffectRetry() {
        List<HardwareSensorAttendanceHelper.SampleProblem> problems = new ArrayList<>();
        HardwareSensorAttendanceHelper.SampleDelivery abandoned =
                new HardwareSensorAttendanceHelper.SampleDelivery((sample, problem) -> problems.add(problem));
        abandoned.cancel();
        abandoned.finish(null, MOCK);
        assertTrue(problems.isEmpty());

        HardwareSensorAttendanceHelper.SampleDelivery retry =
                new HardwareSensorAttendanceHelper.SampleDelivery((sample, problem) -> problems.add(problem));
        retry.finish(null, UNAVAILABLE);
        retry.finish(null, MOCK);
        assertEquals(java.util.Collections.singletonList(UNAVAILABLE), problems);
    }

    @Test
    public void missingDeviceIdHasNoFallback() {
        assertNull(HardwareSensorAttendanceHelper.getDeviceId(null));
    }
}
