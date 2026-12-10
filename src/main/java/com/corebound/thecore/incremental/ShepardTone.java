package com.corebound.thecore.incremental;

import java.util.List;

/**
 * Matches the Shepard tone implementation used by HyCraftCrates.
 *
 * <p>One octave is represented by two octave-spaced voices. Their gains crossfade with
 * sine/cosine curves, while the lower voice climbs from 0.5 to 1.0 and wraps on the next cycle.
 * This avoids the abrupt/root-biased envelope in a linear pitch implementation.
 */
public final class ShepardTone {
    public static final float MIN_PITCH = 0.5f;
    public static final float MAX_PITCH = 2.0f;

    public record Voice(float pitch, float volume) {
        public Voice {
            if (!Float.isFinite(pitch) || pitch < MIN_PITCH || pitch > MAX_PITCH) {
                throw new IllegalArgumentException("Shepard pitch must be between 0.5 and 2.0.");
            }
            if (!Float.isFinite(volume) || volume < 0.0f) {
                throw new IllegalArgumentException("Shepard volume must be a non-negative finite number.");
            }
        }
    }

    private ShepardTone() {
    }

    /**
     * Builds one HyCraft-style Shepard step.
     *
     * @param step monotonic hit counter
     * @param steps number of hits per octave
     * @param volume master volume
     */
    public static List<Voice> voices(int step, int steps, float volume) {
        if (!Float.isFinite(volume) || volume <= 0.0f) {
            return List.of();
        }
        int cycle = Math.max(2, steps);
        double position = Math.floorMod(step, cycle) / (double) cycle;
        float lowPitch = (float) (0.5 * Math.pow(2.0, position));
        float lowGain = (float) (Math.pow(Math.sin(position * Math.PI / 2.0), 2.0));
        float highGain = (float) (Math.pow(Math.cos(position * Math.PI / 2.0), 2.0));

        float lowVolume = volume * 0.24f * lowGain;
        float highVolume = volume * 0.24f * highGain;
        float highPitch = Math.min(MAX_PITCH, lowPitch * 2.0f);

        if (lowVolume < 0.02f && highVolume < 0.02f) {
            return List.of();
        }
        if (lowVolume < 0.02f) {
            return List.of(new Voice(highPitch, highVolume));
        }
        if (highVolume < 0.02f) {
            return List.of(new Voice(lowPitch, lowVolume));
        }
        return List.of(
                new Voice(lowPitch, lowVolume),
                new Voice(highPitch, highVolume));
    }
}
