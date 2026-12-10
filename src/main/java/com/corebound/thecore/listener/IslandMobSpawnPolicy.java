package com.corebound.thecore.listener;

import com.corebound.thecore.island.IslandSettings;
import org.bukkit.event.entity.CreatureSpawnEvent;

final class IslandMobSpawnPolicy {
    private IslandMobSpawnPolicy() {
    }

    static boolean shouldRemoveLoadedHostile(
            CreatureSpawnEvent.SpawnReason reason,
            boolean insideIsland,
            boolean inIslandChunk,
            boolean hostileMobsEnabled) {
        return (insideIsland || inIslandChunk)
                && (!hostileMobsEnabled
                        || !insideIsland && reason == CreatureSpawnEvent.SpawnReason.NATURAL);
    }

    static boolean shouldCancel(
            CreatureSpawnEvent.SpawnReason reason,
            boolean hostile,
            boolean insideIsland,
            boolean inIslandChunk,
            IslandSettings settings) {
        if (reason == CreatureSpawnEvent.SpawnReason.NATURAL && !insideIsland && inIslandChunk) {
            return true;
        }

        if (hostile && (insideIsland || inIslandChunk)) {
            if (!settings.hostileMobs()) {
                return true;
            }
            if (reason == CreatureSpawnEvent.SpawnReason.NATURAL && !insideIsland) {
                return true;
            }
        }

        if (!insideIsland) {
            return false;
        }
        return reason == CreatureSpawnEvent.SpawnReason.SPAWNER && !settings.spawners()
                || !hostile && !settings.passiveMobs();
    }
}
