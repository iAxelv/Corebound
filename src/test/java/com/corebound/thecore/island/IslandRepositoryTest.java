package com.corebound.thecore.island;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IslandRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void savesRanksPermissionOverridesAndSpawn() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Path file = temporaryDirectory.resolve("islands.yml");
        IslandRepository repository = new IslandRepository(file.toFile());
        long index = repository.reserveNextIndex();
        IslandData island = new IslandData(
                owner, "home", index, 100, -100, true, 1L, Map.of(), Set.of(), Set.of(),
                IslandSettings.defaults())
                .withMember(member, true, 2L)
                .withRank(member, IslandRank.MODERATOR)
                .withPermissionMinimum(IslandPermission.INVITE, IslandRank.MEMBER)
                .withPermissionOverride(member, IslandPermission.DELETE, true)
                .withAllPermissions(member, false)
                .withSpawn(new IslandSpawn(101.25, 73, -99.5, 65.0f, -12.0f))
                .withUpgrades(new IslandUpgrades(2, 1, 3, 14, true));
        repository.add(island);

        assertEquals(island, repository.byIndex(index).orElseThrow());
        IslandData loaded = new IslandRepository(file.toFile()).byOwner(owner).orElseThrow();

        assertEquals(IslandRank.MODERATOR, loaded.rank(member));
        assertTrue(loaded.hasPermission(member, IslandPermission.DELETE));
        assertFalse(loaded.hasPermission(member, IslandPermission.INVITE));
        assertEquals(new IslandSpawn(101.25, 73, -99.5, 65.0f, -12.0f), loaded.spawn());
        assertEquals(new IslandUpgrades(2, 1, 3, 14, true), loaded.upgrades());
    }

    @Test
    void ownershipTransferChangesRepositoryOwnerKeyAtomically() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Path file = temporaryDirectory.resolve("transfer.yml");
        IslandRepository repository = new IslandRepository(file.toFile());
        long index = repository.reserveNextIndex();
        IslandData island = new IslandData(
                owner, "home", index, 0, 0, true, 1L, Map.of(), Set.of(), Set.of(),
                IslandSettings.defaults())
                .withMember(member, true, 2L);
        repository.add(island);

        repository.transferOwnership(owner, island.withOwner(member, 3L));

        assertTrue(repository.byOwner(owner).isEmpty());
        assertEquals(IslandRank.OWNER, repository.byOwner(member).orElseThrow().rank(member));
        assertEquals(IslandRank.ADMINISTRATOR, repository.byOwner(member).orElseThrow().rank(owner));
    }

    @Test
    void oldIslandRecordsRequestOneTimeHopperCountMigration() throws Exception {
        UUID owner = UUID.randomUUID();
        Path file = temporaryDirectory.resolve("legacy-island.yml");
        Files.writeString(file, "last-index: 0\nislands:\n  " + owner + ":\n"
                + "    name: legacy\n    index: 0\n    center-x: 0\n    center-z: 0\n"
                + "    open: true\n    created-at: 1\n");

        IslandData loaded = new IslandRepository(file.toFile()).byOwner(owner).orElseThrow();

        assertEquals(0, loaded.upgrades().radiusLevel());
        assertEquals(0, loaded.upgrades().memberCapacityLevel());
        assertEquals(0, loaded.upgrades().hopperCapacityLevel());
        assertFalse(loaded.upgrades().hopperCountInitialized());
    }

    @Test
    void registersEveryReservedIndexWhenCreationsFinishOutOfOrder() throws Exception {
        Path file = temporaryDirectory.resolve("concurrent-islands.yml");
        IslandRepository repository = new IslandRepository(file.toFile());
        List<IslandData> islands = new ArrayList<>();
        for (int index = 0; index < 50; index++) {
            long reserved = repository.reserveNextIndex();
            islands.add(new IslandData(
                    UUID.randomUUID(), "island_" + index, reserved, index * 10L, index * -10L,
                    true, index, Map.of(), Set.of(), Set.of(), IslandSettings.defaults()));
        }

        for (int index = islands.size() - 1; index >= 0; index--) {
            repository.add(islands.get(index));
        }

        assertEquals(50, repository.all().size());
        for (IslandData island : islands) {
            assertEquals(island, repository.byIndex(island.index()).orElseThrow());
        }
        assertEquals(50, repository.nextIndex());
        assertEquals(50, new IslandRepository(file.toFile()).all().size());
    }

    @Test
    void rejectsIslandWhoseIndexWasNeverReserved() throws Exception {
        IslandRepository repository = new IslandRepository(
                temporaryDirectory.resolve("unreserved-island.yml").toFile());
        IslandData island = new IslandData(
                UUID.randomUUID(), "unreserved", 0, 0, 0, true, 1L,
                Map.of(), Set.of(), Set.of(), IslandSettings.defaults());

        assertThrows(IllegalStateException.class, () -> repository.add(island));
    }
}
