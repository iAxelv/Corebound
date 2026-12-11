package com.corebound.thecore.island;

import java.util.Map;

public final class IslandLevelMath {
    private IslandLevelMath() {
    }

    public static long level(Map<IslandLevelBlock, Long> counts, Map<IslandLevelBlock, Long> weights) {
        long level = 0;
        for (IslandLevelBlock block : IslandLevelBlock.values()) {
            long count = Math.max(0, counts.getOrDefault(block, 0L));
            long weight = Math.max(0, weights.getOrDefault(block, block.defaultWeight()));
            level = saturatedAdd(level, saturatedMultiply(count, weight));
        }
        return level;
    }

    public static long contribution(IslandLevelBlock block, long count, long weight) {
        return saturatedMultiply(Math.max(0, count), Math.max(0, weight));
    }

    private static long saturatedMultiply(long left, long right) {
        if (left == 0 || right == 0) {
            return 0;
        }
        return left > Long.MAX_VALUE / right ? Long.MAX_VALUE : left * right;
    }

    private static long saturatedAdd(long left, long right) {
        return left > Long.MAX_VALUE - right ? Long.MAX_VALUE : left + right;
    }
}
