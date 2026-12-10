package com.corebound.thecore.listener;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.corebound.thecore.island.IslandSettings;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.junit.jupiter.api.Test;

class IslandMobSpawnPolicyTest {
    @Test
    void naturalHostilesMustSpawnInsideTheIslandAreaEvenInAnIntersectingChunk() {
        IslandSettings settings = IslandSettings.defaults();

        assertFalse(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.NATURAL, true, true, true, settings));
        assertTrue(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.NATURAL, true, false, true, settings));
        assertFalse(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.NATURAL, true, false, false, settings));
    }

    @Test
    void naturalPassiveMobsDoNotSpawnOutsideTheBorderInAnIslandEdgeChunk() {
        assertTrue(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.NATURAL, false, false, true, IslandSettings.defaults()));
        assertFalse(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.NATURAL, false, false, false, IslandSettings.defaults()));
    }

    @Test
    void disablingHostilesBlocksEverySpawnReasonWithoutChangingSpawnerOrPassiveSettings() {
        IslandSettings noHostiles = IslandSettings.defaults().toggle("hostileMobs");

        assertTrue(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.NATURAL, true, true, true, noHostiles));
        assertTrue(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.CUSTOM, true, true, true, noHostiles));
        assertTrue(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.CUSTOM, true, false, true, noHostiles));
        assertFalse(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.CUSTOM, true, false, false, noHostiles));
        assertFalse(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.NATURAL, false, true, true, noHostiles));
    }

    @Test
    void loadedInvalidNaturalHostilesAreRemovedOnlyNearIslandPlayAreas() {
        assertTrue(IslandMobSpawnPolicy.shouldRemoveLoadedHostile(
                CreatureSpawnEvent.SpawnReason.NATURAL, false, true, true));
        assertFalse(IslandMobSpawnPolicy.shouldRemoveLoadedHostile(
                CreatureSpawnEvent.SpawnReason.CUSTOM, false, true, true));
        assertFalse(IslandMobSpawnPolicy.shouldRemoveLoadedHostile(
                CreatureSpawnEvent.SpawnReason.NATURAL, false, false, true));
        assertTrue(IslandMobSpawnPolicy.shouldRemoveLoadedHostile(
                CreatureSpawnEvent.SpawnReason.CUSTOM, false, true, false));
    }

    @Test
    void spawnersToggleRemainsSeparateFromHostileMobToggle() {
        IslandSettings noSpawners = IslandSettings.defaults().toggle("spawners");

        assertTrue(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.SPAWNER, true, true, true, noSpawners));
        assertFalse(IslandMobSpawnPolicy.shouldCancel(
                CreatureSpawnEvent.SpawnReason.CUSTOM, true, true, true, noSpawners));
    }
}
