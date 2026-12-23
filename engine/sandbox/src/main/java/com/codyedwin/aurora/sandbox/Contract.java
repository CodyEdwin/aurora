package com.codyedwin.aurora.sandbox;

/**
 * One contract on a board or in a player's active log. Board offers are generated deterministically
 * by {@link ContractBoard}; accepted contracts are copied into {@link CareerState} and progressed by
 * {@link SandboxWorld#progressContracts(int, String, int)}.
 */
public final class Contract {
    public enum Status { OFFERED, ACTIVE, COMPLETE, CLAIMED, ABANDONED }

    /** Unique deterministic id: "type-system-planet-epoch-slot". */
    public String id = "";
    public ContractType type;
    public Faction faction;
    public String title = "";
    public String description = "";
    public String targetKey = "";
    public int targetCount = 1;
    public int progress;
    public int rewardCredits;
    public int rewardRep;
    public Item rewardItem;
    public int rewardItemCount;
    public int epoch;
    public int systemId, planetId;
    public Status status = Status.OFFERED;

    public boolean isComplete() {
        return progress >= targetCount;
    }

    public String progressLabel() {
        return Math.min(progress, targetCount) + "/" + targetCount;
    }

    public String statusLabel() {
        if (status == Status.ACTIVE && isComplete()) {
            return "COMPLETE - CLAIM";
        }
        return switch (status) {
            case OFFERED -> "OPEN";
            case ACTIVE -> "ACTIVE";
            case COMPLETE -> "COMPLETE - CLAIM";
            case CLAIMED -> "CLAIMED";
            case ABANDONED -> "ABANDONED";
        };
    }

    /** Copy of this contract with the requested status (progress is preserved for offers = 0). */
    public Contract copy() {
        Contract c = new Contract();
        c.id = id;
        c.type = type;
        c.faction = faction;
        c.title = title;
        c.description = description;
        c.targetKey = targetKey;
        c.targetCount = targetCount;
        c.progress = progress;
        c.rewardCredits = rewardCredits;
        c.rewardRep = rewardRep;
        c.rewardItem = rewardItem;
        c.rewardItemCount = rewardItemCount;
        c.epoch = epoch;
        c.systemId = systemId;
        c.planetId = planetId;
        c.status = status;
        return c;
    }
}
