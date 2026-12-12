package com.corebound.thecore.clan;

/**
 * One row of the clan progression table. {@code requiredPoints} is the amount of clan
 * points spent by {@code /clan rankup} to leave this level; it is ignored at max level.
 */
public record ClanLevel(int level, int requiredPoints, int maxMembers, int pointsPerKill) {
}
