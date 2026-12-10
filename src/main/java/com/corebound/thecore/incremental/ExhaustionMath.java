package com.corebound.thecore.incremental;

/** Pure calculations for applying probabilistic vanilla player exhaustion. */
public final class ExhaustionMath {
    private static final float MAX_EXHAUSTION = 40.0f;

    private ExhaustionMath() {
    }

    public static boolean roll(double probability, double sample) {
        if (!Double.isFinite(probability) || probability < 0.0 || probability > 1.0) {
            throw new IllegalArgumentException("Probability must be between 0 and 1.");
        }
        if (!Double.isFinite(sample) || sample < 0.0 || sample >= 1.0) {
            throw new IllegalArgumentException("Random sample must be between 0 (inclusive) and 1 (exclusive).");
        }
        return sample < probability;
    }

    public static float addCost(float currentExhaustion, float cost) {
        if (!Float.isFinite(currentExhaustion) || currentExhaustion < 0.0f
                || !Float.isFinite(cost) || cost < 0.0f) {
            throw new IllegalArgumentException("Exhaustion and its cost must be finite and non-negative.");
        }
        return Math.min(MAX_EXHAUSTION, currentExhaustion + cost);
    }
}
