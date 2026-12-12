package com.corebound.thecore.clan;

import java.util.Locale;

public enum ClanRank {
    MEMBER(0, "clan-rank-member"),
    MODERATOR(1, "clan-rank-moderator"),
    ADMINISTRATOR(2, "clan-rank-administrator"),
    LEADER(3, "clan-rank-leader");

    private final int level;
    private final String messageKey;

    ClanRank(int level, String messageKey) {
        this.level = level;
        this.messageKey = messageKey;
    }

    public int level() {
        return level;
    }

    public String messageKey() {
        return messageKey;
    }

    public String configName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ClanRank fromConfig(String value, ClanRank fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }
}
