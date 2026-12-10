package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ShepardToneTest {
    @Test
    void octaveLayersCrossfadeAtTheCycleBoundary() {
        List<ShepardTone.Voice> start = ShepardTone.voices(0, 12, 1.0f);
        assertEquals(1, start.size());
        assertEquals(1.0f, start.get(0).pitch(), 1e-5);

        List<ShepardTone.Voice> nearEnd = ShepardTone.voices(11, 12, 1.0f);
        assertTrue(nearEnd.stream().anyMatch(v -> v.pitch() == 0.9438743f));
        assertEquals(start, ShepardTone.voices(12, 12, 1.0f));
    }

    @Test
    void pitchesStayInMinecraftRangeAndGainsCrossfadeSmoothly() {
        for (int steps = 2; steps <= 64; steps++) {
            for (int step = -128; step <= 128; step++) {
                for (ShepardTone.Voice voice : ShepardTone.voices(step, steps, 1.0f)) {
                    assertTrue(voice.pitch() >= 0.5f && voice.pitch() <= 2.0f);
                    assertTrue(voice.volume() >= 0.0f && voice.volume() <= 0.24f);
                }
            }
        }
    }

    @Test
    void ignoresMutedOrInvalidMasterVolume() {
        assertTrue(ShepardTone.voices(3, 12, 0.0f).isEmpty());
        assertTrue(ShepardTone.voices(3, 12, -1.0f).isEmpty());
        assertTrue(ShepardTone.voices(3, 12, Float.NaN).isEmpty());
        assertTrue(ShepardTone.voices(3, 12, Float.POSITIVE_INFINITY).isEmpty());
    }
}
