package com.codyedwin.aurora.sandbox;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * v0.9 per-player career state: chosen background, credits, faction reputation, use-based skills,
 * active contracts, crew roster, survey data and the latest checkpoint scan outcome. Pure data with
 * clamping helpers; {@link SandboxWorld} owns every mutation so the host stays authoritative.
 */
public final class CareerState {
    public enum ScanResult { NONE, CLEAN, PASSED, CAUGHT }

    public static final int MAX_ACTIVE_CONTRACTS = 3;
    public static final int BASE_MAX_CREW = 4;

    /** Legacy v0.8 saves default to a Trader career with 0 credits and no crew. */
    public Background background = Background.TRADER;
    /** False for freshly joined players until they pick a background at start selection. */
    public boolean backgroundChosen = true;
    public int credits;
    public int surveyData;
    public int completedContracts;
    public int abandonedContracts;
    public int scanCount;
    public ScanResult lastScanResult = ScanResult.NONE;
    public String lastScanMessage = "";
    public int nextCrewId = 1;
    /** Host-side surface bounty cooldown (seconds; not persisted). */
    public float bountyCooldown;

    private final EnumMap<Faction, Integer> reputation = new EnumMap<>(Faction.class);
    private final EnumMap<Skill, Integer> skillXp = new EnumMap<>(Skill.class);
    private final LinkedHashMap<String, Contract> contracts = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, CrewMember> crew = new LinkedHashMap<>();
    private final LinkedHashSet<String> surveyedBodies = new LinkedHashSet<>();
    private final LinkedHashSet<String> questOutcomes = new LinkedHashSet<>();

    public CareerState() {
        for (Faction f : Faction.values()) {
            reputation.put(f, 0);
        }
        for (Skill s : Skill.values()) {
            skillXp.put(s, 0);
        }
    }

    /** Deep copy used for host-authoritative local state views and UI snapshots. */
    public CareerState copy() {
        CareerState c = new CareerState();
        c.background = background;
        c.backgroundChosen = backgroundChosen;
        c.credits = credits;
        c.surveyData = surveyData;
        c.completedContracts = completedContracts;
        c.abandonedContracts = abandonedContracts;
        c.scanCount = scanCount;
        c.lastScanResult = lastScanResult;
        c.lastScanMessage = lastScanMessage;
        c.nextCrewId = nextCrewId;
        c.bountyCooldown = bountyCooldown;
        for (Faction f : Faction.values()) {
            c.reputation.put(f, rep(f));
        }
        for (Skill s : Skill.values()) {
            c.skillXp.put(s, skillXp(s));
        }
        for (Contract ct : contracts.values()) {
            c.contracts.put(ct.id, ct.copy());
        }
        for (CrewMember cm : crew.values()) {
            c.crew.put(cm.id, cm.copy());
        }
        c.surveyedBodies.addAll(surveyedBodies);
        c.questOutcomes.addAll(questOutcomes);
        return c;
    }

    // ------------------------------------------------------------------ credits

    public boolean canAfford(int cost) {
        return cost >= 0 && credits >= cost;
    }

    /** Spends credits if affordable; never lets credits go negative. */
    public boolean spend(int cost) {
        if (cost < 0 || credits < cost) {
            return false;
        }
        credits -= cost;
        return true;
    }

    public void earn(int amount) {
        if (amount > 0) {
            credits += amount;
        }
    }

    // ------------------------------------------------------------------ factions

    public int rep(Faction f) {
        return f == null ? 0 : reputation.getOrDefault(f, 0);
    }

    public int setRep(Faction f, int value) {
        int v = Faction.clamp(value);
        if (f != null) {
            reputation.put(f, v);
        }
        return v;
    }

    public int addRep(Faction f, int delta) {
        return setRep(f, rep(f) + delta);
    }

    public Faction.Tier tier(Faction f) {
        return Faction.tier(rep(f));
    }

    public boolean hasOutcome(Faction f, int index) {
        return questOutcomes.contains(f.outcomeKey(index));
    }

    public void recordOutcome(Faction f, int index) {
        questOutcomes.add(f.outcomeKey(index));
    }

    public LinkedHashSet<String> questOutcomes() {
        return questOutcomes;
    }

    // ------------------------------------------------------------------ skills

    public int skillXp(Skill s) {
        return s == null ? 0 : skillXp.getOrDefault(s, 0);
    }

    public int skillRank(Skill s) {
        return Skill.rankForXp(skillXp(s));
    }

    public void setSkillXp(Skill s, int xp) {
        if (s != null) {
            skillXp.put(s, Math.max(0, Math.min(Skill.MAX_XP, xp)));
        }
    }

    /** Adds XP after a multiplier; returns true when the rank increased. */
    public boolean addSkillXp(Skill s, int baseXp, float mult) {
        if (s == null || baseXp <= 0) {
            return false;
        }
        int before = skillRank(s);
        int gain = Math.max(1, Math.round(baseXp * Math.max(0.1f, mult)));
        skillXp.put(s, Math.min(Skill.MAX_XP, skillXp(s) + gain));
        return skillRank(s) > before;
    }

    public float combatDamageMult() {
        return 1f + 0.05f * skillRank(Skill.COMBAT);
    }

    public float tradeBuyMult() {
        return 1f - 0.04f * skillRank(Skill.TRADE);
    }

    public float tradeSellMult() {
        return 1f + 0.04f * skillRank(Skill.TRADE);
    }

    public float surveySellMult() {
        return 1f + 0.08f * skillRank(Skill.SURVEY);
    }

    public float smugglingDetectionMult() {
        return (float) Math.pow(0.90, skillRank(Skill.SMUGGLING));
    }

    public float fenceSkillMult() {
        return 1f + 0.05f * skillRank(Skill.SMUGGLING);
    }

    public float outpostProductionMult() {
        return 1f + 0.05f * skillRank(Skill.ENGINEERING);
    }

    public int outpostStorageBonus() {
        return 3 * skillRank(Skill.ENGINEERING);
    }

    public float jumpRangeMult() {
        return 1f + 0.03f * skillRank(Skill.PILOTING);
    }

    // ------------------------------------------------------------------ contracts

    public Map<String, Contract> contracts() {
        return contracts;
    }

    public int activeContractCount() {
        return contracts.size();
    }

    public Contract contract(String id) {
        return id == null ? null : contracts.get(id);
    }

    // ------------------------------------------------------------------ crew

    public Map<Integer, CrewMember> crew() {
        return crew;
    }

    public CrewMember crewById(int id) {
        return crew.get(id);
    }

    public CrewMember crewAt(CrewStation station) {
        if (station == null || station == CrewStation.UNASSIGNED) {
            return null;
        }
        for (CrewMember c : crew.values()) {
            if (c.station == station) {
                return c;
            }
        }
        return null;
    }

    /** Sum of levels assigned to the station (0 when nobody is posted there). */
    public int stationLevels(CrewStation station) {
        int n = 0;
        for (CrewMember c : crew.values()) {
            if (c.station == station) {
                n += c.rankLabel();
            }
        }
        return n;
    }

    public float gunnerDamageMult() {
        return 1f + 0.08f * stationLevels(CrewStation.GUNNER);
    }

    public float engineerProductionMult() {
        return 1f + 0.06f * stationLevels(CrewStation.ENGINEER);
    }

    public int quartermasterCargoBonus() {
        return 2 * stationLevels(CrewStation.QUARTERMASTER);
    }

    public float quartermasterSellMult() {
        return 1f + 0.04f * stationLevels(CrewStation.QUARTERMASTER);
    }

    public float surveyorSellMult() {
        return 1f + 0.06f * stationLevels(CrewStation.SURVEYOR);
    }

    public int surveyorScanBonus() {
        return stationLevels(CrewStation.SURVEYOR) >= 2 ? 1 : 0;
    }

    /** Total wages due per wage period after the employer's background wage modifier. */
    public int wagesDue() {
        int total = 0;
        for (CrewMember c : crew.values()) {
            total += Math.max(1, Math.round(c.wage * background.wageMult));
        }
        return total;
    }

    // ------------------------------------------------------------------ surveys

    public LinkedHashSet<String> surveyedBodies() {
        return surveyedBodies;
    }
}
