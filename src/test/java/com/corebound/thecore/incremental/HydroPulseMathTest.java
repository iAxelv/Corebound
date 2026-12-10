package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HydroPulseMathTest {
    @Test
    void countdownRoundsUpAndStopsAtZero() {
        assertEquals(30, HydroPulseMath.secondsRemaining(30_000L, 0L));
        assertEquals(2, HydroPulseMath.secondsRemaining(1_001L, 0L));
        assertEquals(1, HydroPulseMath.secondsRemaining(1_000L, 1L));
        assertEquals(0, HydroPulseMath.secondsRemaining(999L, 1_000L));
    }
}
