package com.corebound.thecore.clan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClanRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void persistsClansAndReloadsEveryField() throws Exception {
        Path file = temporaryDirectory.resolve("clans.yml");
        ClanRepository repository = new ClanRepository(file.toFile());
        long now = 1_700_000_000_000L;
        UUID clanId = UUID.randomUUID();
        UUID leader = UUID.randomUUID();
        UUID moderator = UUID.randomUUID();
        UUID ally = UUID.randomUUID();
        ClanData clan = new ClanData(
                clanId, "Aurora", "AUR", leader, now, 320.5, 3, true,
                Map.of(moderator, now + 1L), Map.of(moderator, ClanRank.MODERATOR),
                Set.of(ally), Set.of(ally));

        repository.add(clan);

        assertEquals(clan, repository.byId(clanId).orElseThrow());
        assertEquals(clan, repository.byName("AURORA").orElseThrow());
        assertEquals(clan, repository.byName("aurora").orElseThrow());
        assertEquals(clan, repository.byMember(leader).orElseThrow());
        assertEquals(clan, repository.byMember(moderator).orElseThrow());
        assertTrue(repository.byMember(UUID.randomUUID()).isEmpty());
        assertEquals(1, repository.all().size());

        ClanData loaded = new ClanRepository(file.toFile()).byId(clanId).orElseThrow();
        assertEquals(clan, loaded);
        assertEquals("Aurora", loaded.name());
        assertEquals("AUR", loaded.tag());
        assertEquals(leader, loaded.leader());
        assertEquals(now, loaded.createdAt());
        assertEquals(320.5, loaded.points());
        assertEquals(3, loaded.level());
        assertTrue(loaded.pvp());
        assertEquals(ClanRank.MODERATOR, loaded.rank(moderator));
        assertEquals(ClanRank.MODERATOR, loaded.memberRanks().get(moderator));
        assertEquals(now + 1L, loaded.members().get(moderator));
        assertEquals(Set.of(ally), loaded.alliances());
        assertEquals(Set.of(ally), loaded.alliancePvp());
        assertEquals(ClanRank.LEADER, loaded.rank(leader));
    }

    @Test
    void replaceUpdatesTheStoredSnapshot() throws Exception {
        Path file = temporaryDirectory.resolve("replace.yml");
        ClanRepository repository = new ClanRepository(file.toFile());
        UUID clanId = UUID.randomUUID();
        UUID leader = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        ClanData original = new ClanData(
                clanId, "Aurora", "AUR", leader, 10L, 50, 1, false,
                Map.of(), Map.of(), Set.of(), Set.of());
        repository.add(original);

        ClanData updated = original
                .withName("Borealis")
                .withPoints(900)
                .withLevel(4)
                .withPvp(true)
                .withMember(member, true, 20L)
                .withRank(member, ClanRank.ADMINISTRATOR);
        repository.replace(updated);

        assertEquals(updated, repository.byId(clanId).orElseThrow());
        assertEquals(1, repository.all().size());
        ClanData reloaded = new ClanRepository(file.toFile()).byId(clanId).orElseThrow();
        assertEquals("Borealis", reloaded.name());
        assertEquals(900.0, reloaded.points());
        assertEquals(4, reloaded.level());
        assertTrue(reloaded.pvp());
        assertEquals(ClanRank.ADMINISTRATOR, reloaded.rank(member));
    }

    @Test
    void removeDeletesTheClanAndSurvivesReload() throws Exception {
        Path file = temporaryDirectory.resolve("remove.yml");
        ClanRepository repository = new ClanRepository(file.toFile());
        UUID clanId = UUID.randomUUID();
        UUID leader = UUID.randomUUID();
        repository.add(new ClanData(
                clanId, "Aurora", "AUR", leader, 10L, 50, 1, false,
                Map.of(), Map.of(), Set.of(), Set.of()));

        repository.remove(clanId);

        assertTrue(repository.byId(clanId).isEmpty());
        assertTrue(repository.all().isEmpty());
        assertFalse(new ClanRepository(file.toFile()).byId(clanId).isPresent());
        assertEquals(0, new ClanRepository(file.toFile()).all().size());
    }

    @Test
    void rejectsDuplicateClanIds() throws Exception {
        Path file = temporaryDirectory.resolve("duplicate.yml");
        ClanRepository repository = new ClanRepository(file.toFile());
        UUID clanId = UUID.randomUUID();
        ClanData clan = new ClanData(
                clanId, "Aurora", "AUR", UUID.randomUUID(), 10L, 50, 1, false,
                Map.of(), Map.of(), Set.of(), Set.of());
        repository.add(clan);

        assertThrows(IllegalStateException.class, () -> repository.add(clan));
        assertEquals(1, repository.all().size());
    }
}
