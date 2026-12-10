package com.corebound.thecore.incremental;

import java.util.ArrayList;
import java.util.List;

/**
 * Approximates a Shepard scale with Minecraft note-block pitches.
 *
 * <p>A real Shepard tone is a stack of sine waves separated by octaves and weighted by a
 * bell-shaped spectral envelope. Sliding the whole stack by one octave is inaudible because the
 * stack is identical after the slide, so the ear hears a tone that keeps rising without ever
 * getting higher. Minecraft only exposes a {@code 0.5-2.0} pitch multiplier, so this class
 * approximates the illusion with a chromatic scale that wraps by octaves: the root climbs from
 * {@code 0.5} to just below {@code 1.0} over one cycle and then restarts at {@code 0.5}. That
 * restart is the same pitch class as the {@code 1.0} endpoint the cycle would reach, so the scale
 * sounds like it keeps climbing instead of resetting. An octave-above voice fades in during the
 * cycle to mask the restart and add brightness.
 */
public final class ShepardTone {
    public static final float MIN_PITCH = 0.5f;
    public static final float MAX_PITCH = 2.0f;
    private static final float ROOT_FADE = 0.20f;
    private static final float OCTAVE_VOLUME = 0.30f;
    private static final double EPSILON = 1.0e-6;

    /**
     * One sound to play for a Shepard step. {@code pitch} is always inside the range accepted by
     * {@link org.bukkit.World#playSound(org.bukkit.Location, org.bukkit.Sound, float, float)}.
     */
    public record Voice(float pitch, float volume) {
        public Voice {
            if (!Float.isFinite(pitch) || pitch < MIN_PITCH - EPSILON || pitch > MAX_PITCH + EPSILON) {
                throw new IllegalArgumentException("Shepard pitch must be between 0.5 and 2.0.");
            }
            if (!Float.isFinite(volume) || volume < 0.0f) {
                throw new IllegalArgumentException("Shepard volume must be a non-negative finite number.");
            }
            pitch = Math.max(MIN_PITCH, Math.min(MAX_PITCH, pitch));
        }
    }

    private ShepardTone() {
    }

    /**
     * Builds the voices for one hit.
     *
     * @param step   monotonically increasing hit counter; only its position in the cycle matters
     * @param steps  number of hits per octave cycle (a chromatic octave is 12)
     * @param volume master volume, usually the configured core hit volume
     * @return one or two octave-spaced voices, ordered from low to high
     */
    public static List<Voice> voices(int step, int steps, float volume) {
        if (!Float.isFinite(volume) || volume <= 0.0f) {
            return List.of();
        }
        int cycle = Math.max(2, steps);
        int phaseStep = Math.floorMod(step, cycle);
        double phase = phaseStep / (double) cycle;
        double root = MIN_PITCH * Math.pow(2.0, phase);
        float rootVolume = (float) (volume * (1.0 - ROOT_FADE * phase));
        float octaveVolume = (float) (volume * OCTAVE_VOLUME * phase);

        List<Voice> voices = new ArrayList<>(2);
        addVoice(voices, root, rootVolume);
        addVoice(voices, root * 2.0, octaveVolume);
        return List.copyOf(voices);
    }

    private static void addVoice(List<Voice> voices, double pitch, float volume) {
        if (volume <= 0.0f || pitch < MIN_PITCH - EPSILON || pitch > MAX_PITCH + EPSILON) {
            return;
        }
        voices.add(new Voice((float) pitch, volume));
    }
}
