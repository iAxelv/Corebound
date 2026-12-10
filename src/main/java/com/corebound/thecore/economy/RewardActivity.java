package com.corebound.thecore.economy;

public enum RewardActivity {
    CORE("core"),
    MINING("mining"),
    HOE("hoe"),
    LOGGING("logging"),
    MOB_KILL("mob-kill");

    private final String path;

    RewardActivity(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }

    public String transactionType() {
        return "corebound:reward_" + path;
    }
}
