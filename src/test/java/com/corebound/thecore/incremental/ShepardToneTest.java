package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ShepardToneTest {
    @Test
    void climbsChromaticallyAndWrapsOneOctave() {
        for (int step = 0; step < 12; step++) {
            float root = ShepardTone.voices(step, 12, 1.0f).get(0).pitch();
            double semitones = 12.0 * Math.log(root / ShepardTone.MIN_PITCH) / Math.log(2.0);
            assertEquals((double) step, semitones, 1.0e-6);
        }

        List<ShepardTone.Voice> first = ShepardTone.voices(0, 12, 1.0f);
        assertEquals(1, first.size());
        assertEquals(0.5f, first.get(0).pitch(), 1.0e-6f);
        assertEquals(1.0f, first.get(0).volume(), 1.0e-6f);

        List<ShepardTone.Voice> middle = ShepardTone.voices(6, 12, 1.0f);
        assertEquals(2, middle.size());
        assertEquals(0.70710677f, middle.get(0).pitch(), 1.0e-5f);
        assertEquals(1.4142135f, middle.get(1).pitch(), 1.0e-5f);
        assertEquals(0.9f, middle.get(0).volume(), 1.0e-5f);
        assertEquals(0.15f, middle.get(1).volume(), 1.0e-5f);

        List<ShepardTone.Voice> last = ShepardTone.voices(11, 12, 1.0f);
        assertEquals(0.9438743f, last.get(0).pitch(), 1.0e-5f);
        assertEquals(1.8877486f, last.get(1).pitch(), 1.0e-5f);

        assertEquals(first, ShepardTone.voices(12, 12, 1.0f));
    }

    @Test
    void keepsEveryVoiceInsideMinecraftPitchRange() {
        for (int steps = 2; steps <= 64; steps++) {
            for (int step = -128; step <= 128; step++) {
                for (ShepardTone.Voice voice : ShepardTone.voices(step, steps, 1.0f)) {
                    assertTrue(voice.pitch() >= ShepardTone.MIN_PITCH);
                    assertTrue(voice.pitch() <= ShepardTone.MAX_PITCH);
                    assertTrue(voice.volume() >= 0.0f);
                    assertTrue(voice.volume() <= 1.0f);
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

    @Test
    void rejectsVoicesOutsideThePlayableRange() {
        assertThrows(IllegalArgumentException.class, () -> new ShepardTone.Voice(0.4f, 1.0f));
        assertThrows(IllegalArgumentException.class, () -> new ShepardTone.Voice(2.1f, 1.0f));
        assertThrows(IllegalArgumentException.class, () -> new ShepardTone.Voice(1.0f, -0.1f));
    }
}
