package com.corebound.thecore.clan;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import com.corebound.thecore.message.Messages;

/**
 * Clan domain service: creation, membership, ranks, alliances, PvP rules, points and
 * clan chat. All persistent mutations go through {@link ClanRepository}; transient state
 * (invites, alliance requests, chat toggles, kill blacklist) is kept in memory only.
 */
public final class ClanService {
    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9_]+");

    private final JavaPlugin plugin;
    private final ClanRepository repository;
    private final Messages messages;
    private final Map<UUID, ClanInvite> invites = new ConcurrentHashMap<>();
    private final Map<UUID, PendingAlliance> allianceRequests = new ConcurrentHashMap<>();
    private final Map<UUID, Map<UUID, Long>> killBlacklist = new ConcurrentHashMap<>();
    private final Set<UUID> clanChats = ConcurrentHashMap.newKeySet();
    private ClanLevels levels = ClanLevels.defaults();

    private record ClanInvite(UUID clanId, ScheduledTask expiry) {
    }

    private record PendingAlliance(UUID requesterClanId) {
    }

    public ClanService(JavaPlugin plugin, ClanRepository repository, Messages messages) {
        this.plugin = plugin;
        this.repository = repository;
        this.messages = messages;
        this.levels = ClanLevels.load(plugin.getConfig());
    }

    public void reloadConfiguration() {
        this.levels = ClanLevels.load(plugin.getConfig());
    }

    public ClanLevels levels() {
        return levels;
    }

    public ClanRepository repository() {
        return repository;
    }

    // ------------------------------------------------------------------ queries

    public Optional<ClanData> clanOf(UUID playerId) {
        return repository.byMember(playerId);
    }

    public Optional<ClanData> byName(String name) {
        return repository.byName(name);
    }

    public Optional<ClanData> byId(UUID id) {
        return repository.byId(id);
    }

    public Optional<String> pendingInviteClanName(UUID playerId) {
        ClanInvite invite = invites.get(playerId);
        if (invite == null) {
            return Optional.empty();
        }
        return repository.byId(invite.clanId()).map(ClanData::name);
    }

    public List<String> pendingAllianceNames(ClanData clan) {
        PendingAlliance pending = allianceRequests.get(clan.id());
        if (pending == null) {
            return List.of();
        }
        return repository.byId(pending.requesterClanId())
                .map(requester -> List.of(requester.name()))
                .orElse(List.of());
    }

    public List<String> allianceNames(ClanData clan) {
        return clan.alliances().stream()
                .map(repository::byId)
                .flatMap(Optional::stream)
                .map(ClanData::name)
                .toList();
    }

    public List<ClanData> all() {
        return repository.all();
    }

    public List<ClanData> topByPoints(int limit) {
        List<ClanData> sorted = new ArrayList<>(repository.all());
        sorted.sort(Comparator.comparingDouble(ClanData::points).reversed()
                .thenComparing(ClanData::name, String.CASE_INSENSITIVE_ORDER));
        return sorted.size() <= limit ? sorted : new ArrayList<>(sorted.subList(0, Math.max(0, limit)));
    }

    public ClanRank rankOf(ClanData clan, UUID playerId) {
        return clan.rank(playerId);
    }

    public boolean hasRank(ClanData clan, UUID playerId, ClanRank minimum) {
        return clan.rank(playerId).level() >= minimum.level();
    }

    public int maxMembers(ClanData clan) {
        return levels.maxMembers(clan.level());
    }

    public int requiredPoints(ClanData clan) {
        return levels.requiredPoints(clan.level());
    }

    /** Renders points without a decimal part for whole numbers and with one decimal for halves. */
    public String formatPoints(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    public int pointsPerKill(ClanData clan) {
        return levels.pointsPerKill(clan.level());
    }

    public boolean isMaxLevel(ClanData clan) {
        return clan.level() >= levels.maxLevel();
    }

    public boolean areAllied(ClanData first, ClanData second) {
        return first.alliances().contains(second.id()) || second.alliances().contains(first.id());
    }

    public boolean areAllied(UUID firstClanId, UUID secondClanId) {
        if (firstClanId.equals(secondClanId)) {
            return false;
        }
        return repository.byId(firstClanId)
                .map(clan -> clan.alliances().contains(secondClanId))
                .orElse(false);
    }

    public Component tagComponent(ClanData clan) {
        return messages.parseComponent(clan.tag());
    }

    public String tagLegacy(ClanData clan) {
        return LegacyComponentSerializer.legacySection().serialize(tagComponent(clan));
    }

    public String playerName(UUID playerId) {
        return Optional.ofNullable(Bukkit.getOfflinePlayer(playerId).getName())
                .orElse(playerId.toString());
    }

    // ------------------------------------------------------------------ creation / deletion

    public boolean create(Player player, String name) {
        if (clanOf(player.getUniqueId()).isPresent()) {
            messages.send(player, "clan-already-in-clan");
            return false;
        }
        if (!validName(name)) {
            messages.send(player, "clan-name-invalid", Map.of("max", Integer.toString(levels.nameMaxLength())));
            return false;
        }
        if (repository.byName(name).isPresent()) {
            messages.send(player, "clan-name-taken");
            return false;
        }
        ClanData clan = new ClanData(UUID.randomUUID(), name, "", player.getUniqueId(),
                System.currentTimeMillis(), 0, 0, false, Map.of(), Map.of(), Set.of(), Set.of());
        try {
            repository.add(clan);
        } catch (IOException | IllegalStateException exception) {
            saveFailure(player, exception);
            return false;
        }
        messages.send(player, "clan-created", Map.of("name", name));
        return true;
    }

    public boolean delete(ClanData clan) {
        String name = clan.name();
        Set<UUID> memberIds = clan.allMemberIds();
        if (!removeClanCascade(clan)) {
            return false;
        }
        for (UUID memberId : memberIds) {
            clearClanChat(memberId);
            Player online = Bukkit.getPlayer(memberId);
            if (online != null) {
                messages.send(online, "clan-deleted", Map.of("name", name));
            }
        }
        return true;
    }

    private boolean removeClanCascade(ClanData clan) {
        try {
            repository.remove(clan.id());
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not delete clan '" + clan.name() + "'.", exception);
            return false;
        }
        invites.entrySet().removeIf(entry -> entry.getValue().clanId().equals(clan.id()));
        allianceRequests.remove(clan.id());
        allianceRequests.entrySet().removeIf(entry -> entry.getValue().requesterClanId().equals(clan.id()));
        killBlacklist.remove(clan.id());
        for (ClanData other : repository.all()) {
            if (other.alliances().contains(clan.id())) {
                try {
                    repository.replace(other.withAlliance(clan.id(), false));
                } catch (IOException exception) {
                    plugin.getLogger().log(Level.SEVERE,
                            "Could not remove broken alliance with '" + clan.name() + "'.", exception);
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ membership

    public boolean invite(Player actor, Player target) {
        ClanData clan = requireRank(actor, ClanRank.MODERATOR);
        if (clan == null) {
            return false;
        }
        if (target.getUniqueId().equals(actor.getUniqueId())) {
            messages.send(actor, "clan-target-self");
            return false;
        }
        if (clan.isMember(target.getUniqueId())) {
            messages.send(actor, "clan-target-already-member");
            return false;
        }
        if (repository.byMember(target.getUniqueId()).isPresent()) {
            messages.send(actor, "clan-target-has-clan");
            return false;
        }
        if (clan.memberCount() >= maxMembers(clan)) {
            messages.send(actor, "clan-full");
            return false;
        }
        ClanInvite previous = invites.remove(target.getUniqueId());
        if (previous != null) {
            previous.expiry().cancel();
        }
        ScheduledTask expiry = plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, task ->
                invites.remove(target.getUniqueId()), levels.inviteSeconds() * 20L);
        invites.put(target.getUniqueId(), new ClanInvite(clan.id(), expiry));
        messages.send(actor, "clan-invite-sent", Map.of("name", target.getName()));
        messages.send(target, "clan-invite-received", Map.of(
                "name", playerName(actor.getUniqueId()), "clan", clan.name()));
        return true;
    }

    public boolean join(Player player, String clanName) {
        ClanInvite invite = invites.get(player.getUniqueId());
        if (invite == null) {
            messages.send(player, "clan-invite-not-found");
            return false;
        }
        Optional<ClanData> found = repository.byId(invite.clanId());
        if (found.isEmpty() || !found.get().name().equalsIgnoreCase(clanName)) {
            invites.remove(player.getUniqueId());
            invite.expiry().cancel();
            messages.send(player, "clan-invite-not-found");
            return false;
        }
        if (clanOf(player.getUniqueId()).isPresent()) {
            messages.send(player, "clan-already-in-clan");
            return false;
        }
        ClanData clan = found.get();
        if (clan.memberCount() >= maxMembers(clan)) {
            messages.send(player, "clan-full");
            return false;
        }
        ClanData updated = clan.withMember(player.getUniqueId(), true, System.currentTimeMillis());
        try {
            repository.replace(updated);
        } catch (IOException exception) {
            saveFailure(player, exception);
            return false;
        }
        ClanInvite completed = invites.remove(player.getUniqueId());
        if (completed != null) {
            completed.expiry().cancel();
        }
        messages.send(player, "clan-joined", Map.of("name", clan.name()));
        broadcast(updated, player.getUniqueId(), "clan-member-joined",
                Map.of("user", player.getName()));
        return true;
    }

    public boolean leave(Player player) {
        Optional<ClanData> found = clanOf(player.getUniqueId());
        if (found.isEmpty()) {
            messages.send(player, "clan-not-in-clan");
            return false;
        }
        ClanData clan = found.get();
        if (clan.leader().equals(player.getUniqueId())) {
            messages.send(player, "clan-owner-cannot-leave");
            return false;
        }
        ClanData updated = clan.withMember(player.getUniqueId(), false, 0);
        try {
            repository.replace(updated);
        } catch (IOException exception) {
            saveFailure(player, exception);
            return false;
        }
        clearClanChat(player.getUniqueId());
        messages.send(player, "clan-left", Map.of("name", clan.name()));
        broadcast(updated, player.getUniqueId(), "clan-member-left",
                Map.of("user", player.getName()));
        return true;
    }

    public boolean kick(Player actor, String targetName) {
        ClanData clan = requireRank(actor, ClanRank.MODERATOR);
        if (clan == null) {
            return false;
        }
        UUID targetId = resolveMember(clan, targetName);
        if (targetId == null || targetId.equals(clan.leader())) {
            messages.send(actor, "clan-member-not-found");
            return false;
        }
        if (targetId.equals(actor.getUniqueId())) {
            messages.send(actor, "clan-target-self");
            return false;
        }
        ClanRank actorRank = clan.rank(actor.getUniqueId());
        ClanRank targetRank = clan.rank(targetId);
        if (actorRank.level() <= targetRank.level()) {
            messages.send(actor, "clan-rank-action-higher-only");
            return false;
        }
        ClanData updated = clan.withMember(targetId, false, 0);
        try {
            repository.replace(updated);
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        String name = playerName(targetId);
        clearClanChat(targetId);
        broadcast(updated, actor.getUniqueId(), "clan-member-kicked",
                Map.of("user", name, "actor", actor.getName()));
        Player online = Bukkit.getPlayer(targetId);
        if (online != null) {
            messages.send(online, "clan-kicked-target", Map.of("name", clan.name()));
        }
        messages.send(actor, "clan-kick-success", Map.of("name", name));
        return true;
    }

    public boolean changeRank(Player actor, String targetName, boolean promote) {
        ClanData clan = requireRank(actor, ClanRank.ADMINISTRATOR);
        if (clan == null) {
            return false;
        }
        UUID targetId = resolveMember(clan, targetName);
        if (targetId == null || targetId.equals(clan.leader())) {
            messages.send(actor, "clan-member-not-found");
            return false;
        }
        ClanRank actorRank = clan.rank(actor.getUniqueId());
        ClanRank targetRank = clan.rank(targetId);
        if (actorRank.level() <= targetRank.level()) {
            messages.send(actor, "clan-rank-action-higher-only");
            return false;
        }
        if (promote && targetRank.level() >= ClanRank.ADMINISTRATOR.level()) {
            messages.send(actor, "clan-rank-already-highest");
            return false;
        }
        if (!promote && targetRank == ClanRank.MEMBER) {
            messages.send(actor, "clan-rank-already-lowest");
            return false;
        }
        ClanRank updatedRank = ClanRank.values()[targetRank.ordinal() + (promote ? 1 : -1)];
        try {
            repository.replace(clan.withRank(targetId, updatedRank));
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        broadcast(clan, actor.getUniqueId(), "clan-rank-changed", Map.of(
                "actor", actor.getName(),
                "user", playerName(targetId),
                "rank", messages.legacy(updatedRank.messageKey())));
        return true;
    }

    public boolean transfer(Player actor, String targetName) {
        Optional<ClanData> found = clanOf(actor.getUniqueId());
        if (found.isEmpty()) {
            messages.send(actor, "clan-not-in-clan");
            return false;
        }
        ClanData clan = found.get();
        if (!clan.leader().equals(actor.getUniqueId())) {
            messages.send(actor, "clan-leader-only");
            return false;
        }
        UUID targetId = resolveMember(clan, targetName);
        if (targetId == null || targetId.equals(actor.getUniqueId())) {
            messages.send(actor, "clan-member-not-found");
            return false;
        }
        try {
            repository.replace(clan.withLeader(targetId, System.currentTimeMillis()));
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        String targetPlayerName = playerName(targetId);
        Player online = Bukkit.getPlayer(targetId);
        if (online != null) {
            messages.send(online, "clan-transfer-received", Map.of("name", actor.getName()));
        }
        broadcast(clan, targetId, "clan-transfer-broadcast",
                Map.of("actor", actor.getName(), "user", targetPlayerName));
        messages.send(actor, "clan-transfer-sent", Map.of("name", targetPlayerName));
        return true;
    }

    // ------------------------------------------------------------------ identity

    public boolean rename(Player actor, String newName) {
        ClanData clan = requireRank(actor, ClanRank.ADMINISTRATOR);
        if (clan == null) {
            return false;
        }
        if (clan.name().equalsIgnoreCase(newName)) {
            messages.send(actor, "clan-name-same");
            return false;
        }
        if (!validName(newName)) {
            messages.send(actor, "clan-name-invalid", Map.of("max", Integer.toString(levels.nameMaxLength())));
            return false;
        }
        Optional<ClanData> existing = repository.byName(newName);
        if (existing.isPresent() && !existing.get().id().equals(clan.id())) {
            messages.send(actor, "clan-name-taken");
            return false;
        }
        try {
            repository.replace(clan.withName(newName));
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        messages.send(actor, "clan-renamed", Map.of("name", newName));
        broadcast(clan, actor.getUniqueId(), "clan-renamed-broadcast",
                Map.of("actor", actor.getName(), "name", newName));
        return true;
    }

    public boolean setTag(Player actor, String rawTag) {
        ClanData clan = requireRank(actor, ClanRank.ADMINISTRATOR);
        if (clan == null) {
            return false;
        }
        String tag = rawTag == null ? "" : rawTag.trim();
        String plain = messages.parseText(tag).trim();
        if (plain.isEmpty() || plain.length() > levels.tagMaxLength()) {
            messages.send(actor, "clan-tag-invalid", Map.of("max", Integer.toString(levels.tagMaxLength())));
            return false;
        }
        try {
            repository.replace(clan.withTag(tag));
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        messages.send(actor, "clan-tag-updated");
        broadcast(clan, actor.getUniqueId(), "clan-tag-updated-broadcast",
                Map.of("actor", actor.getName(), "tag", tag));
        return true;
    }

    public boolean togglePvp(Player actor) {
        ClanData clan = requireRank(actor, ClanRank.ADMINISTRATOR);
        if (clan == null) {
            return false;
        }
        boolean enabled = !clan.pvp();
        try {
            repository.replace(clan.withPvp(enabled));
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        messages.send(actor, enabled ? "clan-pvp-enabled" : "clan-pvp-disabled");
        broadcast(clan, actor.getUniqueId(), enabled ? "clan-pvp-enabled-broadcast" : "clan-pvp-disabled-broadcast",
                Map.of("actor", actor.getName()));
        return true;
    }

    // ------------------------------------------------------------------ alliances

    public boolean requestAlliance(Player actor, String clanName) {
        ClanData clan = requireLeader(actor);
        if (clan == null) {
            return false;
        }
        Optional<ClanData> found = repository.byName(clanName);
        if (found.isEmpty()) {
            messages.send(actor, "clan-not-found");
            return false;
        }
        ClanData target = found.get();
        if (target.id().equals(clan.id())) {
            messages.send(actor, "clan-alliance-self");
            return false;
        }
        if (areAllied(clan, target)) {
            messages.send(actor, "clan-already-allied");
            return false;
        }
        allianceRequests.put(target.id(), new PendingAlliance(clan.id()));
        messages.send(actor, "clan-alliance-sent", Map.of("clan", target.name()));
        broadcast(target, null, "clan-alliance-received",
                Map.of("clan", clan.name()));
        return true;
    }

    public boolean acceptAlliance(Player actor, String clanName) {
        ClanData clan = requireLeader(actor);
        if (clan == null) {
            return false;
        }
        Optional<ClanData> requesterOpt = repository.byName(clanName);
        if (requesterOpt.isEmpty()) {
            messages.send(actor, "clan-not-found");
            return false;
        }
        ClanData requester = requesterOpt.get();
        PendingAlliance pending = allianceRequests.get(clan.id());
        if (pending == null || !pending.requesterClanId().equals(requester.id())) {
            messages.send(actor, "clan-alliance-request-not-found");
            return false;
        }
        allianceRequests.remove(clan.id());
        if (areAllied(clan, requester)) {
            messages.send(actor, "clan-already-allied");
            return false;
        }
        try {
            repository.replace(clan.withAlliance(requester.id(), true));
            repository.replace(requester.withAlliance(clan.id(), true));
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        broadcast(clan, null, "clan-alliance-formed",
                Map.of("clan", requester.name()));
        broadcast(requester, null, "clan-alliance-formed",
                Map.of("clan", clan.name()));
        return true;
    }

    public boolean breakAlliance(Player actor, String clanName) {
        ClanData clan = requireLeader(actor);
        if (clan == null) {
            return false;
        }
        Optional<ClanData> found = repository.byName(clanName);
        if (found.isEmpty()) {
            messages.send(actor, "clan-not-found");
            return false;
        }
        ClanData target = found.get();
        if (!areAllied(clan, target)) {
            messages.send(actor, "clan-not-allied");
            return false;
        }
        try {
            repository.replace(clan.withAlliance(target.id(), false));
            repository.replace(target.withAlliance(clan.id(), false));
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        broadcast(clan, null, "clan-alliance-broken", Map.of("clan", target.name()));
        broadcast(target, null, "clan-alliance-broken", Map.of("clan", clan.name()));
        return true;
    }

    public boolean toggleAlliancePvp(Player actor, String clanName) {
        ClanData clan = requireRank(actor, ClanRank.ADMINISTRATOR);
        if (clan == null) {
            return false;
        }
        Optional<ClanData> found = repository.byName(clanName);
        if (found.isEmpty()) {
            messages.send(actor, "clan-not-found");
            return false;
        }
        ClanData target = found.get();
        if (!areAllied(clan, target)) {
            messages.send(actor, "clan-not-allied");
            return false;
        }
        boolean enabled = !clan.alliancePvp().contains(target.id());
        ClanData previous = clan;
        boolean firstApplied = false;
        try {
            repository.replace(clan.withAlliancePvp(target.id(), enabled));
            firstApplied = true;
            repository.replace(target.withAlliancePvp(clan.id(), enabled));
        } catch (IOException | IllegalArgumentException exception) {
            if (firstApplied) {
                try {
                    repository.replace(previous);
                } catch (IOException restoreException) {
                    exception.addSuppressed(restoreException);
                }
            }
            plugin.getLogger().log(Level.SEVERE,
                    "Could not toggle alliance PvP between '" + clan.name() + "' and '" + target.name() + "'.",
                    exception);
            messages.send(actor, "data-save-failed");
            return false;
        }
        messages.send(actor, enabled ? "clan-pvpalliance-enabled" : "clan-pvpalliance-disabled",
                Map.of("clan", target.name()));
        return true;
    }

    // ------------------------------------------------------------------ progression

    public boolean rankup(Player actor) {
        ClanData clan = requireRank(actor, ClanRank.ADMINISTRATOR);
        if (clan == null) {
            return false;
        }
        if (isMaxLevel(clan)) {
            messages.send(actor, "clan-rankup-max");
            return false;
        }
        int required = requiredPoints(clan);
        if (clan.points() < required) {
            messages.send(actor, "clan-rankup-insufficient", Map.of(
                    "points", formatPoints(clan.points()),
                    "required", Integer.toString(required),
                    "missing", formatPoints(required - clan.points())));
            return false;
        }
        int newLevel = clan.level() + 1;
        ClanData updated = clan.withPoints(clan.points() - required).withLevel(newLevel);
        try {
            repository.replace(updated);
        } catch (IOException exception) {
            saveFailure(actor, exception);
            return false;
        }
        broadcast(updated, null, "clan-rankup-success", Map.of("level", Integer.toString(newLevel)));
        return true;
    }

    /** Awards clan points for a kill unless the victim is blacklisted or shares the clan. */
    public void awardKill(Player killer, Player victim) {
        Optional<ClanData> killerClanOpt = clanOf(killer.getUniqueId());
        if (killerClanOpt.isEmpty()) {
            return;
        }
        ClanData killerClan = killerClanOpt.get();
        Optional<ClanData> victimClanOpt = clanOf(victim.getUniqueId());
        if (victimClanOpt.isPresent() && victimClanOpt.get().id().equals(killerClan.id())) {
            return;
        }
        long now = System.currentTimeMillis();
        Map<UUID, Long> blacklist = killBlacklist.computeIfAbsent(
                killerClan.id(), ignored -> new ConcurrentHashMap<>());
        Long until = blacklist.get(victim.getUniqueId());
        if (until != null && until > now) {
            return;
        }
        blacklist.put(victim.getUniqueId(), now + levels.killBlacklistSeconds() * 1000L);
        double gained = pointsPerKill(killerClan);
        ClanData updatedKiller = killerClan.withPoints(killerClan.points() + gained);
        try {
            repository.replace(updatedKiller);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not award clan points to '" + killerClan.name() + "'.", exception);
            return;
        }
        broadcast(updatedKiller, null, "clan-points-gained", Map.of(
                "points", formatPoints(gained),
                "victim", victim.getName(),
                "total", formatPoints(updatedKiller.points())));

        // Allied clans receive half of the points earned by the killer's clan. Allies of
        // allies are not rewarded, and an allied victim clan is skipped so it does not both
        // gain the share and lose a point for the death.
        UUID victimClanId = victimClanOpt.map(ClanData::id).orElse(null);
        double share = gained * 0.5;
        for (UUID allyId : killerClan.alliances()) {
            if (allyId.equals(killerClan.id()) || allyId.equals(victimClanId)) {
                continue;
            }
            Optional<ClanData> allyOpt = repository.byId(allyId);
            if (allyOpt.isEmpty()) {
                continue;
            }
            ClanData ally = allyOpt.get();
            ClanData updatedAlly = ally.withPoints(ally.points() + share);
            try {
                repository.replace(updatedAlly);
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE,
                        "Could not award alliance clan points to '" + ally.name() + "'.", exception);
                continue;
            }
            broadcast(updatedAlly, null, "clan-alliance-points-gained", Map.of(
                    "points", formatPoints(share),
                    "victim", victim.getName(),
                    "clan", killerClan.name(),
                    "total", formatPoints(updatedAlly.points())));
        }
    }

    /** Removes one point when a clan member dies and dissolves the clan at the threshold. */
    public void penalizeDeath(Player victim) {
        Optional<ClanData> found = clanOf(victim.getUniqueId());
        if (found.isEmpty()) {
            return;
        }
        ClanData clan = found.get();
        try {
            repository.replace(clan.withPoints(clan.points() - 1));
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not remove clan points from '" + clan.name() + "'.", exception);
            return;
        }
        ClanData updated = clan.withPoints(clan.points() - 1);
        broadcast(updated, null, "clan-points-lost", Map.of(
                "points", "1",
                "victim", victim.getName(),
                "total", formatPoints(updated.points())));
        dissolveIfNeeded(updated);
    }

    private void dissolveIfNeeded(ClanData clan) {
        if (clan.points() > levels.dissolvePoints()) {
            return;
        }
        Set<UUID> memberIds = clan.allMemberIds();
        String name = clan.name();
        if (!removeClanCascade(clan)) {
            return;
        }
        for (UUID memberId : memberIds) {
            clearClanChat(memberId);
            Player online = Bukkit.getPlayer(memberId);
            if (online != null) {
                messages.send(online, "clan-dissolved", Map.of("name", name));
            }
        }
    }

    // ------------------------------------------------------------------ combat rules

    /**
     * True when the two players may damage each other under clan rules: clanmates need
     * {@code /clan pvp} enabled and allied clans need alliance PvP enabled on either side
     * (the toggle is synced to both clans, but either side is accepted for legacy data).
     */
    public boolean canDamage(Player attacker, Player victim) {
        if (attacker.getUniqueId().equals(victim.getUniqueId())) {
            return true;
        }
        Optional<ClanData> attackerClan = clanOf(attacker.getUniqueId());
        Optional<ClanData> victimClan = clanOf(victim.getUniqueId());
        if (attackerClan.isEmpty() || victimClan.isEmpty()) {
            return true;
        }
        ClanData first = attackerClan.get();
        ClanData second = victimClan.get();
        if (first.id().equals(second.id())) {
            return first.pvp();
        }
        if (areAllied(first, second)) {
            return first.alliancePvp().contains(second.id())
                    || second.alliancePvp().contains(first.id());
        }
        return true;
    }

    // ------------------------------------------------------------------ chat

    public boolean toggleClanChat(Player player) {
        if (clanOf(player.getUniqueId()).isEmpty()) {
            messages.send(player, "clan-not-in-clan");
            return false;
        }
        UUID playerId = player.getUniqueId();
        if (!clanChats.add(playerId)) {
            clanChats.remove(playerId);
            messages.send(player, "clan-chat-disabled");
            return false;
        }
        messages.send(player, "clan-chat-enabled");
        return true;
    }

    public void clearClanChat(UUID playerId) {
        clanChats.remove(playerId);
    }

    public boolean isClanChatEnabled(UUID playerId) {
        return clanChats.contains(playerId);
    }

    public void sendClanChat(UUID senderId, Component message) {
        Player sender = Bukkit.getPlayer(senderId);
        Optional<ClanData> found = clanOf(senderId);
        if (sender == null || found.isEmpty()) {
            clanChats.remove(senderId);
            return;
        }
        ClanData clan = found.get();
        Component formatted = messages.format("clan-chat-format", Map.of(
                "rank", messages.component(clan.rank(senderId).messageKey()),
                "username", Component.text(sender.getName()),
                "message", message));
        for (UUID memberId : clan.allMemberIds()) {
            Player recipient = Bukkit.getPlayer(memberId);
            if (recipient != null) {
                recipient.sendMessage(formatted);
            }
        }
    }

    public void broadcast(ClanData clan, UUID excludedPlayer, String messageKey,
                          Map<String, String> replacements) {
        for (UUID memberId : clan.allMemberIds()) {
            if (memberId.equals(excludedPlayer)) {
                continue;
            }
            Player recipient = Bukkit.getPlayer(memberId);
            if (recipient != null) {
                messages.send(recipient, messageKey, replacements);
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private boolean validName(String name) {
        return name != null && !name.isBlank()
                && name.length() <= levels.nameMaxLength()
                && NAME_PATTERN.matcher(name).matches();
    }

    private ClanData requireRank(Player actor, ClanRank minimum) {
        Optional<ClanData> found = clanOf(actor.getUniqueId());
        if (found.isEmpty()) {
            messages.send(actor, "clan-not-in-clan");
            return null;
        }
        if (!hasRank(found.get(), actor.getUniqueId(), minimum)) {
            messages.send(actor, "clan-rank-denied");
            return null;
        }
        return found.get();
    }

    private ClanData requireLeader(Player actor) {
        Optional<ClanData> found = clanOf(actor.getUniqueId());
        if (found.isEmpty()) {
            messages.send(actor, "clan-not-in-clan");
            return null;
        }
        if (!found.get().leader().equals(actor.getUniqueId())) {
            messages.send(actor, "clan-leader-only");
            return null;
        }
        return found.get();
    }

    private UUID resolveMember(ClanData clan, String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null && clan.isMember(online.getUniqueId())) {
            return online.getUniqueId();
        }
        for (UUID memberId : clan.allMemberIds()) {
            if (playerName(memberId).equalsIgnoreCase(name)) {
                return memberId;
            }
        }
        return null;
    }

    private void saveFailure(Player actor, Exception exception) {
        plugin.getLogger().log(Level.SEVERE, "Could not save clan data.", exception);
        messages.send(actor, "data-save-failed");
    }
}
