package com.corebound.thecore.incremental;

final class HydroPulseMath {
    static final double START_CHANCE_PER_SECOND = 0.002;
    static final long DURATION_MILLIS = 30_000L;
    static final long COOLDOWN_MILLIS = 10 * 60 * 1_000L;

    private HydroPulseMath() {
    }

    static int secondsRemaining(long endsAt, long now) {
        long remaining = Math.max(0L, endsAt - now);
        return (int) Math.min(Integer.MAX_VALUE, remaining / 1_000L + (remaining % 1_000L == 0 ? 0 : 1));
    }
}
