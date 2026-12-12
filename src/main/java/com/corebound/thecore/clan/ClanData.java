package com.corebound.thecore.clan;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable clan snapshot. {@code leader} is stored separately (like an island owner);
 * {@code members} and {@code memberRanks} only hold non-leader members. Alliances and
 * their PvP flags are stored by clan id so renames do not break them.
 */
public record ClanData(
        UUID id,
        String name,
        String tag,
        UUID leader,
        long createdAt,
        double points,
        int level,
        boolean pvp,
        Map<UUID, Long> members,
        Map<UUID, ClanRank> memberRanks,
        Set<UUID> alliances,
        Set<UUID> alliancePvp) {

    public ClanData {
        Map<UUID, Long> normalizedMembers = new HashMap<>(members);
        normalizedMembers.remove(leader);
        Map<UUID, ClanRank> normalizedRanks = new HashMap<>();
        for (UUID member : normalizedMembers.keySet()) {
            ClanRank rank = memberRanks.getOrDefault(member, ClanRank.MEMBER);
            normalizedRanks.put(member, rank == ClanRank.LEADER ? ClanRank.ADMINISTRATOR : rank);
        }
        members = Map.copyOf(normalizedMembers);
        memberRanks = Map.copyOf(normalizedRanks);
        alliances = Set.copyOf(alliances);
        alliancePvp = Set.copyOf(alliancePvp);
    }

    public ClanRank rank(UUID playerId) {
        if (leader.equals(playerId)) {
            return ClanRank.LEADER;
        }
        return memberRanks.getOrDefault(playerId, ClanRank.MEMBER);
    }

    public boolean isMember(UUID playerId) {
        return leader.equals(playerId) || members.containsKey(playerId);
    }

    public int memberCount() {
        return members.size() + 1;
    }

    public Set<UUID> allMemberIds() {
        Set<UUID> ids = new HashSet<>(members.keySet());
        ids.add(leader);
        return ids;
    }

    public ClanData withName(String name) {
        return copy(name, tag, leader, createdAt, points, level, pvp, members, memberRanks,
                alliances, alliancePvp);
    }

    public ClanData withTag(String tag) {
        return copy(name, tag, leader, createdAt, points, level, pvp, members, memberRanks,
                alliances, alliancePvp);
    }

    public ClanData withPoints(double points) {
        return copy(name, tag, leader, createdAt, points, level, pvp, members, memberRanks,
                alliances, alliancePvp);
    }

    public ClanData withLevel(int level) {
        return copy(name, tag, leader, createdAt, points, level, pvp, members, memberRanks,
                alliances, alliancePvp);
    }

    public ClanData withPvp(boolean pvp) {
        return copy(name, tag, leader, createdAt, points, level, pvp, members, memberRanks,
                alliances, alliancePvp);
    }

    public ClanData withMember(UUID playerId, boolean member, long joinedAt) {
        Map<UUID, Long> updatedMembers = new HashMap<>(members);
        Map<UUID, ClanRank> updatedRanks = new HashMap<>(memberRanks);
        if (member) {
            if (leader.equals(playerId)) {
                return this;
            }
            updatedMembers.put(playerId, joinedAt);
            updatedRanks.putIfAbsent(playerId, ClanRank.MEMBER);
        } else {
            updatedMembers.remove(playerId);
            updatedRanks.remove(playerId);
        }
        return copy(name, tag, leader, createdAt, points, level, pvp, updatedMembers, updatedRanks,
                alliances, alliancePvp);
    }

    public ClanData withRank(UUID playerId, ClanRank rank) {
        if (leader.equals(playerId) || !members.containsKey(playerId) || rank == ClanRank.LEADER) {
            throw new IllegalArgumentException("Only a non-leader clan member can receive a non-leader rank.");
        }
        Map<UUID, ClanRank> updatedRanks = new HashMap<>(memberRanks);
        updatedRanks.put(playerId, rank);
        return copy(name, tag, leader, createdAt, points, level, pvp, members, updatedRanks,
                alliances, alliancePvp);
    }

    public ClanData withLeader(UUID newLeader, long joinedAt) {
        if (!members.containsKey(newLeader)) {
            throw new IllegalArgumentException("The new clan leader must be an existing member.");
        }
        Map<UUID, Long> updatedMembers = new HashMap<>(members);
        updatedMembers.remove(newLeader);
        updatedMembers.put(leader, joinedAt);
        Map<UUID, ClanRank> updatedRanks = new HashMap<>(memberRanks);
        updatedRanks.remove(newLeader);
        updatedRanks.put(leader, ClanRank.ADMINISTRATOR);
        return copy(name, tag, newLeader, createdAt, points, level, pvp, updatedMembers, updatedRanks,
                alliances, alliancePvp);
    }

    public ClanData withAlliance(UUID clanId, boolean allied) {
        Set<UUID> updatedAlliances = new HashSet<>(alliances);
        Set<UUID> updatedPvp = new HashSet<>(alliancePvp);
        if (allied) {
            updatedAlliances.add(clanId);
        } else {
            updatedAlliances.remove(clanId);
            updatedPvp.remove(clanId);
        }
        return copy(name, tag, leader, createdAt, points, level, pvp, members, memberRanks,
                updatedAlliances, updatedPvp);
    }

    public ClanData withAlliancePvp(UUID clanId, boolean enabled) {
        Set<UUID> updatedAlliances = new HashSet<>(alliances);
        Set<UUID> updatedPvp = new HashSet<>(alliancePvp);
        if (!updatedAlliances.contains(clanId)) {
            throw new IllegalArgumentException("Clan is not an alliance.");
        }
        if (enabled) {
            updatedPvp.add(clanId);
        } else {
            updatedPvp.remove(clanId);
        }
        return copy(name, tag, leader, createdAt, points, level, pvp, members, memberRanks,
                updatedAlliances, updatedPvp);
    }

    private ClanData copy(
            String name,
            String tag,
            UUID leader,
            long createdAt,
            double points,
            int level,
            boolean pvp,
            Map<UUID, Long> members,
            Map<UUID, ClanRank> memberRanks,
            Set<UUID> alliances,
            Set<UUID> alliancePvp) {
        return new ClanData(id, name, tag, leader, createdAt, points, level, pvp,
                members, memberRanks, alliances, alliancePvp);
    }
}
