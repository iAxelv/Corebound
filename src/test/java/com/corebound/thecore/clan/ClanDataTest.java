package com.corebound.thecore.clan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClanDataTest {
    private static final long CREATED_AT = 1_000L;

    private static ClanData clan(
            UUID leader, Map<UUID, Long> members, Map<UUID, ClanRank> ranks) {
        return new ClanData(
                UUID.randomUUID(), "Aurora", "AUR", leader, CREATED_AT, 120, 2, false,
                members, ranks, Set.of(), Set.of());
    }

    @Test
    void leaderIsStoredOutsideMembersAndAlwaysRanksAsLeader() {
        UUID leader = UUID.randomUUID();
        UUID member = UUID.randomUUID();

        ClanData clan = clan(leader,
                Map.of(leader, 1L, member, 2L),
                Map.of(leader, ClanRank.ADMINISTRATOR, member, ClanRank.MODERATOR));

        assertFalse(clan.members().containsKey(leader));
        assertFalse(clan.memberRanks().containsKey(leader));
        assertEquals(ClanRank.LEADER, clan.rank(leader));
        assertEquals(ClanRank.MODERATOR, clan.rank(member));
        assertTrue(clan.isMember(leader));
        assertEquals(1, clan.members().size());
    }

    @Test
    void withMemberAndWithRankChangeMemberRanks() {
        UUID leader = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        ClanData clan = clan(leader, Map.of(), Map.of());

        ClanData joined = clan.withMember(member, true, 5L);
        assertTrue(joined.members().containsKey(member));
        assertEquals(5L, joined.members().get(member));
        assertEquals(ClanRank.MEMBER, joined.rank(member));
        assertFalse(joined.rank(member) == ClanRank.LEADER);

        ClanData promoted = joined.withRank(member, ClanRank.MODERATOR);
        assertEquals(ClanRank.MODERATOR, promoted.rank(member));
        assertEquals(ClanRank.MEMBER, joined.rank(member));

        promoted = promoted.withRank(member, ClanRank.ADMINISTRATOR);
        assertEquals(ClanRank.ADMINISTRATOR, promoted.rank(member));

        ClanData left = promoted.withMember(member, false, 0L);
        assertFalse(left.isMember(member));
        assertFalse(left.members().containsKey(member));
        assertFalse(left.memberRanks().containsKey(member));
    }

    @Test
    void withPointsStoresFractionalHalves() {
        UUID leader = UUID.randomUUID();
        ClanData clan = clan(leader, Map.of(), Map.of());

        ClanData halved = clan.withPoints(0.5);

        assertEquals(0.5, halved.points());
        assertEquals(120.0, clan.points());
    }

    @Test
    void withRankRejectsLeaderNonMembersAndLeaderRank() {
        UUID leader = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        ClanData clan = clan(leader, Map.of(), Map.of()).withMember(member, true, 2L);

        assertThrows(IllegalArgumentException.class,
                () -> clan.withRank(leader, ClanRank.ADMINISTRATOR));
        assertThrows(IllegalArgumentException.class,
                () -> clan.withRank(UUID.randomUUID(), ClanRank.MODERATOR));
        assertThrows(IllegalArgumentException.class,
                () -> clan.withRank(member, ClanRank.LEADER));
    }

    @Test
    void memberCountAndAllMemberIdsIncludeTheLeader() {
        UUID leader = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        ClanData clan = clan(leader, Map.of(), Map.of())
                .withMember(first, true, 2L)
                .withMember(second, true, 3L);

        assertEquals(3, clan.memberCount());
        assertEquals(Set.of(leader, first, second), clan.allMemberIds());
        assertTrue(clan.allMemberIds().contains(leader));

        ClanData single = clan.withMember(first, false, 0L).withMember(second, false, 0L);
        assertEquals(1, single.memberCount());
        assertEquals(Set.of(leader), single.allMemberIds());
    }

    @Test
    void transferringLeadershipMakesTheFormerLeaderAnAdministrator() {
        UUID leader = UUID.randomUUID();
        UUID newLeader = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        ClanData clan = clan(leader, Map.of(), Map.of())
                .withMember(newLeader, true, 2L)
                .withMember(other, true, 3L)
                .withRank(newLeader, ClanRank.MODERATOR);

        ClanData transferred = clan.withLeader(newLeader, 9L);

        assertEquals(newLeader, transferred.leader());
        assertEquals(ClanRank.LEADER, transferred.rank(newLeader));
        assertFalse(transferred.members().containsKey(newLeader));
        assertFalse(transferred.memberRanks().containsKey(newLeader));

        assertTrue(transferred.members().containsKey(leader));
        assertEquals(9L, transferred.members().get(leader));
        assertEquals(ClanRank.ADMINISTRATOR, transferred.rank(leader));
        assertEquals(ClanRank.MEMBER, transferred.rank(other));
        assertEquals(3, transferred.memberCount());
    }

    @Test
    void removingAnAllianceAlsoClearsItsPvpFlag() {
        UUID leader = UUID.randomUUID();
        UUID ally = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        ClanData clan = new ClanData(
                UUID.randomUUID(), "Aurora", "AUR", leader, CREATED_AT, 120, 2, false,
                Map.of(), Map.of(), Set.of(ally), Set.of(ally));

        ClanData removed = clan.withAlliance(ally, false);
        assertFalse(removed.alliances().contains(ally));
        assertFalse(removed.alliancePvp().contains(ally));
        assertTrue(removed.alliances().isEmpty());
        assertTrue(removed.alliancePvp().isEmpty());

        ClanData added = clan.withAlliance(other, true);
        assertTrue(added.alliances().contains(other));
        assertFalse(added.alliancePvp().contains(other));
    }

    @Test
    void alliancePvpCannotBeEnabledForANonAlliedClan() {
        UUID leader = UUID.randomUUID();
        UUID ally = UUID.randomUUID();
        ClanData clan = clan(leader, Map.of(), Map.of());

        assertThrows(IllegalArgumentException.class,
                () -> clan.withAlliancePvp(ally, true));
        assertThrows(IllegalArgumentException.class,
                () -> clan.withAlliancePvp(ally, false));

        ClanData allied = clan.withAlliance(ally, true);
        assertTrue(allied.withAlliancePvp(ally, true).alliancePvp().contains(ally));
        assertFalse(allied.withAlliancePvp(ally, true)
                .withAlliancePvp(ally, false)
                .alliancePvp()
                .contains(ally));
    }
}
