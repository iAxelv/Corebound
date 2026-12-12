package com.corebound.thecore.home;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HomeRepositoryTest {
    @TempDir
    Path directory;

    @Test
    void savesAndLoadsHomesInCreationOrder() throws Exception {
        var file = directory.resolve("homes.yml").toFile();
        UUID playerId = UUID.randomUUID();
        HomeRepository repository = new HomeRepository(file);
        repository.setHome(playerId, "base", new HomeLocation("core_void_world", 10.5, 64.0, -3.25, 90f, 15f));
        repository.setHome(playerId, "farm", new HomeLocation("core_void_world", 1.0, 70.0, 2.0, 0f, 0f));

        HomeRepository loaded = new HomeRepository(file);
        assertEquals(List.of("base", "farm"), List.copyOf(loaded.homes(playerId).keySet()));
        HomeLocation base = loaded.home(playerId, "base").orElseThrow();
        assertEquals("core_void_world", base.worldName());
        assertEquals(10.5, base.x());
        assertEquals(64.0, base.y());
        assertEquals(-3.25, base.z());
        assertEquals(90f, base.yaw());
        assertEquals(15f, base.pitch());
        assertTrue(loaded.home(playerId, "farm").isPresent());
        assertTrue(loaded.home(playerId, "missing").isEmpty());
    }

    @Test
    void overwritesAnExistingHomeWithoutDuplicatingIt() throws Exception {
        var file = directory.resolve("homes.yml").toFile();
        UUID playerId = UUID.randomUUID();
        HomeRepository repository = new HomeRepository(file);
        repository.setHome(playerId, "base", new HomeLocation("core_void_world", 1.0, 2.0, 3.0, 0f, 0f));
        repository.setHome(playerId, "base", new HomeLocation("core_void_world", 4.0, 5.0, 6.0, 30f, 45f));

        HomeRepository loaded = new HomeRepository(file);
        assertEquals(1, loaded.homes(playerId).size());
        assertEquals(4.0, loaded.home(playerId, "base").orElseThrow().x());
        assertEquals(30f, loaded.home(playerId, "base").orElseThrow().yaw());
    }

    @Test
    void deletesHomesAndDropsEmptyPlayers() throws Exception {
        var file = directory.resolve("homes.yml").toFile();
        UUID playerId = UUID.randomUUID();
        HomeRepository repository = new HomeRepository(file);
        repository.setHome(playerId, "base", new HomeLocation("core_void_world", 1.0, 2.0, 3.0, 0f, 0f));
        repository.setHome(playerId, "nether", new HomeLocation("core_void_world", 7.0, 8.0, 9.0, 0f, 0f));

        assertTrue(repository.remove(playerId, "base"));
        assertFalse(repository.remove(playerId, "base"));
        assertTrue(repository.remove(playerId, "nether"));
        assertEquals(0, repository.homes(playerId).size());

        HomeRepository reloaded = new HomeRepository(file);
        assertTrue(reloaded.homes(playerId).isEmpty());
        assertTrue(reloaded.home(playerId, "nether").isEmpty());
    }
}
