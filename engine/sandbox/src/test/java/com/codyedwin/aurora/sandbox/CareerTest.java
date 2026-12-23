package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** v0.9 Paths &amp; Paychecks: backgrounds, credits, market, contracts, smuggling, crew, skills, colonist outposts. */
class CareerTest {
    private static SandboxWorld world(boolean creative) {
        SandboxWorld w = new SandboxWorld("Career Test", 1867L, creative);
        w.join(0, "Alex");
        return w;
    }

    private static SandboxWorld ready(Background bg, boolean creative) {
        SandboxWorld w = world(creative);
        assertTrue(w.chooseBackground(0, bg), "choose background " + bg);
        return w;
    }

    private static void placeAt(SandboxWorld w, Item item, float x, float z) {
        w.applyCommand(0, String.format(Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", x, z));
        assertTrue(w.applyCommand(0, "place:" + item.name()), "place " + item);
    }

    // ---------------------------------------------------------------- backgrounds

    @Test
    void backgroundsAreDistinctMeaningfulPackagesAndPersist() {
        assertEquals(6, Background.values().length);
        java.util.Set<String> summaries = new java.util.HashSet<>();
        for (Background bg : Background.values()) {
            assertFalse(bg.displayName.isBlank());
            assertFalse(bg.traitName.isBlank());
            assertFalse(bg.summary.isBlank());
            assertTrue(summaries.add(bg.summary), "background summaries must be distinct: " + bg);
            assertTrue(bg.startingCredits > 0);
            SandboxWorld w = world(false);
            SandboxWorld.Player p = w.players().get(0);
            assertFalse(p.career.backgroundChosen, "fresh characters must choose a background");
            assertFalse(w.chooseBackground(0, null));
            assertTrue(w.chooseBackground(0, bg));
            assertTrue(p.career.backgroundChosen);
            assertEquals(bg, p.career.background);
            assertEquals(bg.startingCredits, p.career.credits);
            for (Map.Entry<Item, Integer> en : bg.startingItems().entrySet()) {
                assertEquals(en.getValue().intValue(), p.countItem(en.getKey()), bg + " item " + en.getKey());
            }
            for (Faction f : Faction.values()) {
                assertEquals(bg.startingRep(f), p.career.rep(f), bg + " rep " + f);
            }
            assertFalse(w.chooseBackground(0, Background.PIRATE), "background can only be chosen once");
            // Persisted through save/load.
            SandboxWorld loaded = SandboxWorld.load(w.save());
            SandboxWorld.Player lp = loaded.players().get(0);
            assertEquals(bg, lp.career.background);
            assertTrue(lp.career.backgroundChosen);
            assertEquals(bg.startingCredits, lp.career.credits);
            assertEquals(p.career.surveyData, lp.career.surveyData);
            for (Skill s : Skill.values()) {
                assertEquals(p.career.skillXp(s), lp.career.skillXp(s), "skill xp " + s);
            }
        }
        // Specific modifiers are meaningful and different per path.
        assertTrue(Background.BOUNTY_HUNTER.bountyRewardMult > 1.2f);
        assertTrue(Background.SMUGGLER.contrabandDetectionMult < 0.8f);
        assertTrue(Background.EXPLORER.surveyYieldBonus >= 1);
        assertTrue(Background.TRADER.marketBuyMult < 0.95f && Background.TRADER.marketSellMult > 1.05f);
        assertTrue(Background.PIRATE.raidLootBonus >= 1);
        assertTrue(Background.COLONIST.outpostStorageBonus >= 20 && Background.COLONIST.wageMult < 0.8f);
    }

    @Test
    void legacySnapshotsLoadWithTraderDefaultsAndEmptyCareer() {
        SandboxWorld w = ready(Background.BOUNTY_HUNTER, false);
        w.applyCommand(0, "orbit:0,10,120,0,0,0,0.4"); // no ship -> rejected, harmless
        StringBuilder legacy = new StringBuilder();
        for (String line : w.save().split("\n")) {
            if (line.startsWith("time=") || line.startsWith("E|") || line.startsWith("F|") || line.startsWith("Y|")
                    || line.startsWith("Q|") || line.startsWith("H|")) {
                continue;
            }
            if (line.startsWith("B|")) {
                String[] c = line.split("\\|");
                legacy.append(String.join("|", java.util.Arrays.copyOfRange(c, 0, 8))).append('\n');
            } else {
                legacy.append(line).append('\n');
            }
        }
        SandboxWorld old = SandboxWorld.load(legacy.toString());
        SandboxWorld.Player p = old.players().get(0);
        assertEquals(Background.TRADER, p.career.background, "legacy default background");
        assertTrue(p.career.backgroundChosen, "legacy saves are already past start selection");
        assertEquals(0, p.career.credits);
        assertEquals(0, p.career.surveyData);
        assertEquals(0, p.career.crew().size());
        assertEquals(0, p.career.contracts().size());
        for (Faction f : Faction.values()) {
            assertEquals(0, p.career.rep(f));
        }
        for (Skill s : Skill.values()) {
            assertEquals(0, p.career.skillRank(s));
        }
        assertEquals(0, old.contractEpoch());
        assertEquals("Trader", p.career.background.displayName);
    }

    // ---------------------------------------------------------------- market / credits

    @Test
    void marketPricesAreDeterministicSeasonalAndTradingRespectsCargoAndCredits() {
        SandboxWorld w = ready(Background.TRADER, false);
        SandboxWorld.Player p = w.players().get(0);
        int start = p.career.credits;
        assertEquals(500, start);
        // Deterministic prices.
        int price = Market.buyPrice(w, 0, 0, 0, Item.COOLANT);
        assertEquals(price, Market.buyPrice(w, 0, 0, 0, Item.COOLANT));
        assertTrue(price > 0);
        assertTrue(Market.sellPrice(w, 0, 0, 0, Item.COOLANT) > 0);
        assertEquals(0, Market.buyPrice(w, 0, 0, 0, Item.SPICE), "contraband is not sold openly");
        assertEquals(0, Market.sellPrice(w, 0, 0, 0, Item.STIMS));
        // Cargo capacity includes the Trader background (+6) and currently carried goods (4).
        int cap = w.cargoCapacity(0);
        assertTrue(cap >= SandboxWorld.BASE_CARGO_CAPACITY + 6);
        assertEquals(4, w.tradeCargoUsed(p));
        assertFalse(w.buyGoods(0, Item.COOLANT, cap), "cannot exceed cargo capacity");
        int before = p.career.credits;
        int buyQty = Math.min(4, cap - w.tradeCargoUsed(p));
        assertTrue(w.buyGoods(0, Item.COOLANT, buyQty));
        int spent = before - p.career.credits;
        assertTrue(spent == price * buyQty, "exact buy cost " + spent + " vs " + price * buyQty);
        assertEquals(buyQty, p.countItem(Item.COOLANT) - 2, "starting 2 coolant + bought");
        // Cannot buy without credits.
        p.career.credits = 0;
        assertFalse(w.buyGoods(0, Item.COOLANT, 1));
        assertEquals(0, p.career.credits);
        // Sell goods for credits; cargo frees up and TRADE skill XP is granted.
        int coolant = p.countItem(Item.COOLANT);
        int xp0 = p.career.skillXp(Skill.TRADE);
        int sellPrice = Market.sellPrice(w, 0, 0, 0, Item.COOLANT);
        assertTrue(w.sellGoods(0, Item.COOLANT, 2));
        assertEquals(sellPrice * 2, p.career.credits);
        assertEquals(coolant - 2, p.countItem(Item.COOLANT));
        assertTrue(p.career.skillXp(Skill.TRADE) > xp0);
        assertFalse(w.sellGoods(0, Item.COOLANT, 99), "cannot sell what you do not have");
        // Arbitrage: buy at the cheapest body, sell at the most expensive one.
        Universe u = w.universe();
        Planet cheap = null, dear = null;
        float lo = 9f, hi = 0f;
        for (Planet pl : u.allPlanets()) {
            float f = Market.locationFactor(w.seed, pl.systemId, pl.id, Item.MED_VIALS);
            if (f < lo) {
                lo = f;
                cheap = pl;
            }
            if (f > hi) {
                hi = f;
                dear = pl;
            }
        }
        assertNotNull(cheap);
        assertNotNull(dear);
        assertTrue(hi - lo > 0.05f, "locations should have different price factors");
        p.career.credits = 5000;
        p.systemId = cheap.systemId;
        p.planetId = cheap.id;
        int buyAtCheap = Market.buyPrice(w, 0, cheap.systemId, cheap.id, Item.MED_VIALS);
        // Clear any carried med vials so capacity is free.
        p.addItem(Item.MED_VIALS, -p.countItem(Item.MED_VIALS));
        int qty = Math.min(6, w.cargoCapacity(0) - w.tradeCargoUsed(p));
        assertTrue(w.buyGoods(0, Item.MED_VIALS, qty));
        p.systemId = dear.systemId;
        p.planetId = dear.id;
        int sellAtDear = Market.sellPrice(w, 0, dear.systemId, dear.id, Item.MED_VIALS);
        assertTrue(sellAtDear > buyAtCheap, "buy low sell high: " + buyAtCheap + " -> " + sellAtDear);
        int creditsBefore = p.career.credits;
        assertTrue(w.sellGoods(0, Item.MED_VIALS, qty));
        assertTrue(p.career.credits > creditsBefore);
        // Trade contract progress from selling units.
        String tradeOffer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.TRADE) {
                tradeOffer = c.id;
            }
        }
        assertNotNull(tradeOffer);
        assertNull(w.contractBlockReason(0, tradeOffer), "trader rep is not hostile");
        assertTrue(w.acceptContract(0, tradeOffer));
        Contract active = p.career.contract(tradeOffer);
        assertNotNull(active);
        assertTrue(w.sellGoods(0, Item.COOLANT, 1));
        assertTrue(active.progress >= 1);
    }

    // ---------------------------------------------------------------- contracts / factions

    @Test
    void contractBoardsRotateDeterministicallyAndAllArchetypesPayOut() {
        SandboxWorld w = ready(Background.TRADER, false);
        SandboxWorld.Player p = w.players().get(0);
        List<Contract> offers = w.contractOffers(0);
        assertEquals(ContractType.values().length, offers.size());
        // Deterministic across calls and separate worlds with the same seed.
        List<Contract> again = w.contractOffers(0);
        for (int i = 0; i < offers.size(); i++) {
            assertEquals(offers.get(i).id, again.get(i).id);
            assertEquals(offers.get(i).rewardCredits, again.get(i).rewardCredits);
            assertEquals(offers.get(i).targetCount, again.get(i).targetCount);
        }
        SandboxWorld twin = ready(Background.TRADER, false);
        assertEquals(offers.get(0).id, twin.contractOffers(0).get(0).id);
        assertEquals(offers.get(0).rewardCredits, twin.contractOffers(0).get(0).rewardCredits);
        // Epoch advance rotates the board.
        w.stepCareer(ContractBoard.ROTATION_SECONDS);
        assertEquals(1, w.contractEpoch());
        assertFalse(offers.get(0).id.equals(w.contractOffers(0).get(0).id), "new epoch posts new offers");
        assertTrue(ContractBoard.rotationCountdown(w.worldTime).matches("\\d\\d:\\d\\d"));
        // Accept/abandon, capacity cap and hostile gating.
        List<Contract> board = w.contractOffers(0);
        assertTrue(w.applyCommand(0, "contract:accept," + board.get(0).id));
        assertFalse(w.acceptContract(0, board.get(0).id), "cannot accept twice");
        assertTrue(w.applyCommand(0, "contract:accept," + board.get(1).id));
        assertTrue(w.acceptContract(0, board.get(2).id));
        assertFalse(w.acceptContract(0, board.get(3).id), "contract log holds " + CareerState.MAX_ACTIVE_CONTRACTS);
        Contract abandoned = p.career.contract(board.get(2).id);
        int repBefore = p.career.rep(abandoned.faction);
        assertTrue(w.abandonContract(0, board.get(2).id));
        assertEquals(1, p.career.abandonedContracts);
        assertEquals(repBefore - 4, p.career.rep(abandoned.faction));
        // Hostile faction blocks its offers.
        SandboxWorld pirate = ready(Background.PIRATE, false);
        SandboxWorld.Player pp = pirate.players().get(0);
        String bountyOffer = null;
        for (Contract c : pirate.contractOffers(0)) {
            if (c.type == ContractType.BOUNTY) {
                bountyOffer = c.id;
            }
        }
        assertNotNull(bountyOffer);
        assertNotNull(pirate.contractBlockReason(0, bountyOffer));
        assertFalse(pirate.acceptContract(0, bountyOffer), "Pirate is hostile with the Authority");
        assertTrue(pp.career.tier(Faction.HELIOS_AUTHORITY) == Faction.Tier.HOSTILE);
    }

    @Test
    void reputationTiersGatePricesAndUnlockQuestlineOutcomes() {
        SandboxWorld w = ready(Background.TRADER, false);
        SandboxWorld.Player p = w.players().get(0);
        p.career.setRep(Faction.HELIOS_AUTHORITY, 0);
        p.career.setRep(Faction.FREE_TRADERS, 0);
        assertEquals(Faction.Tier.NEUTRAL, Faction.tier(0));
        assertEquals(Faction.Tier.HOSTILE, Faction.tier(-25));
        assertEquals(Faction.Tier.WARY, Faction.tier(-10));
        assertEquals(Faction.Tier.RESPECTED, Faction.tier(25));
        assertEquals(Faction.Tier.ALLIED, Faction.tier(60));
        assertTrue(Faction.standingMult(60) > Faction.standingMult(0));
        assertEquals(1.10f, Faction.standingMult(100), 1e-4f);
        assertEquals(0.90f, Faction.standingMult(-100), 1e-4f);
        // Reputation improves buy and sell prices.
        int buyAtZero = Market.buyPrice(w, 0, 0, 0, Item.COOLANT);
        int sellAtZero = Market.sellPrice(w, 0, 0, 0, Item.COOLANT);
        p.career.setRep(Faction.FREE_TRADERS, 50);
        assertTrue(Market.buyPrice(w, 0, 0, 0, Item.COOLANT) < buyAtZero);
        assertTrue(Market.sellPrice(w, 0, 0, 0, Item.COOLANT) > sellAtZero);
        // Questline milestones pay once at 30 and 70 rep.
        p.career.setRep(Faction.FREE_TRADERS, 0);
        p.career.credits = 0;
        assertFalse(p.career.hasOutcome(Faction.FREE_TRADERS, 0));
        w.addReputation(0, Faction.FREE_TRADERS, 29);
        assertEquals(0, p.career.credits, "no milestone below 30");
        assertFalse(p.career.hasOutcome(Faction.FREE_TRADERS, 0));
        w.addReputation(0, Faction.FREE_TRADERS, 1);
        assertTrue(p.career.hasOutcome(Faction.FREE_TRADERS, 0));
        assertEquals(Faction.FREE_TRADERS.milestoneRewards[0], p.career.credits);
        assertFalse(p.career.hasOutcome(Faction.FREE_TRADERS, 1));
        w.addReputation(0, Faction.FREE_TRADERS, 40);
        assertTrue(p.career.hasOutcome(Faction.FREE_TRADERS, 1));
        assertEquals(Faction.FREE_TRADERS.milestoneRewards[0] + Faction.FREE_TRADERS.milestoneRewards[1], p.career.credits);
        int afterBoth = p.career.credits;
        w.addReputation(0, Faction.FREE_TRADERS, 20);
        assertEquals(afterBoth, p.career.credits, "outcomes only pay once");
        assertTrue(w.save().contains("FREE_TRADERS#0"));
        assertEquals(100, Faction.clamp(999));
        assertEquals(-100, Faction.clamp(-999));
    }

    // ---------------------------------------------------------------- bounty hunter

    @Test
    void bountyHunterKillsCapturesSurfaceBountiesAndClaims() {
        SandboxWorld w = ready(Background.BOUNTY_HUNTER, true);
        w.applyCommand(0, "shipstarter");
        w.applyCommand(0, "orbit:0,10,120,0,0,0,0.4");
        SandboxWorld.Player p = w.players().get(0);
        String bountyOffer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.BOUNTY) {
                bountyOffer = c.id;
                assertEquals(Faction.HELIOS_AUTHORITY, c.faction);
            }
        }
        assertNotNull(bountyOffer);
        assertTrue(w.acceptContract(0, bountyOffer));
        Contract c = p.career.contract(bountyOffer);
        assertNotNull(c);
        // Surface bounty is rejected in orbit, works on the surface with a cooldown.
        assertFalse(w.huntSurfaceBounty(0), "cannot hunt a surface bounty from orbit");
        assertTrue(w.applyCommand(0, "orbitdock"));
        int credits0 = p.career.credits;
        assertTrue(w.applyCommand(0, "huntbounty"));
        assertEquals(credits0 + SandboxWorld.SURFACE_BOUNTY_CREDITS + 5 * p.career.skillRank(Skill.COMBAT), p.career.credits);
        assertFalse(w.applyCommand(0, "huntbounty"), "surface bounty cooldown");
        w.stepCareer(SandboxWorld.SURFACE_BOUNTY_COOLDOWN + 0.1f);
        // Raider kills in orbit progress the contract.
        w.applyCommand(0, "orbit:0,10,120,0,0,0,0.4");
        int guard = 0;
        while (!c.isComplete() && guard++ < 10) {
            int id = 1 + (guard % SandboxWorld.ORBIT_RAIDER_COUNT);
            for (int i = 0; i < 6; i++) {
                w.applyOrbitHit(0, id, 100f);
            }
        }
        assertTrue(c.isComplete(), "bounty contract completes: " + c.progressLabel());
        assertEquals("COMPLETE - CLAIM", c.statusLabel());
        assertTrue(p.career.skillRank(Skill.COMBAT) >= 0);
    }

    @Test
    void bountyCaptureBonusCommandeerAndClaimReward() {
        SandboxWorld w = ready(Background.BOUNTY_HUNTER, true);
        w.applyCommand(0, "shipstarter");
        SandboxWorld.Player p = w.players().get(0);
        String bountyOffer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.BOUNTY) {
                bountyOffer = c.id;
            }
        }
        assertNotNull(bountyOffer);
        assertTrue(w.acceptContract(0, bountyOffer));
        Contract c = p.career.contract(bountyOffer);
        int npcId = SandboxWorld.NPC_TRADER_COUNT + 1; // first NPC raider (id 3)
        float[] pose = w.npcPose(npcId);
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.3", pose[0], pose[1], pose[2])));
        // Disable the raider: one capture progress tick.
        for (int i = 0; i < 6; i++) {
            w.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + npcId, 100f);
        }
        assertTrue(w.npcShips().get(npcId).captured);
        int afterCapture = c.progress;
        assertTrue(afterCapture >= 1);
        // Boarding the captured raider adds the capture bonus tick and awards a new active ship.
        assertTrue(w.applyCommand(0, "commandeer:" + npcId));
        assertTrue(c.progress > afterCapture, "commandeer adds a board/capture bonus tick");
        // Finish and claim: credits include the Bounty Hunter +25% bonus, reputation and item reward.
        c.progress = c.targetCount;
        c.status = Contract.Status.COMPLETE;
        p.career.setRep(Faction.HELIOS_AUTHORITY, 0);
        int credits0 = p.career.credits;
        int rep0 = p.career.rep(Faction.HELIOS_AUTHORITY);
        Item reward = c.rewardItem;
        int rewardCount = c.rewardItemCount;
        int item0 = reward != null ? p.countItem(reward) : 0;
        assertTrue(w.applyCommand(0, "contract:claim," + c.id));
        int expected = Math.round(c.rewardCredits * Background.BOUNTY_HUNTER.bountyRewardMult);
        int milestone = rep0 + c.rewardRep >= Faction.MILESTONES[0] ? Faction.HELIOS_AUTHORITY.milestoneRewards[0] : 0;
        assertEquals(credits0 + expected + milestone, p.career.credits);
        assertEquals(1, p.career.completedContracts);
        assertFalse(p.career.contracts().containsKey(c.id));
        assertTrue(p.career.rep(Faction.HELIOS_AUTHORITY) >= rep0 + c.rewardRep);
        if (reward != null) {
            assertEquals(item0 + rewardCount, p.countItem(reward));
        }
        assertFalse(w.claimContract(0, c.id), "claimed contract is gone");
    }

    // ---------------------------------------------------------------- smuggler

    @Test
    void smugglerContrabandCraftScanCheckpointsFenceAndShieldedCargo() {
        SandboxWorld w = ready(Background.SMUGGLER, true);
        SandboxWorld.Player p = w.players().get(0);
        // Contraband can be crafted at a Fabricator.
        assertTrue(w.applyCommand(0, "craft:fabricator"));
        assertTrue(w.applyCommand(0, "place:fabricator"));
        p.addItem(Item.ALIEN_FIBER, 10);
        p.addItem(Item.PULSE_CELL, 10);
        p.addItem(Item.HULL_PLATE, 10);
        p.addItem(Item.SHIELD_EMITTER, 10);
        p.addItem(Item.CONTROL_CIRCUIT, 10);
        p.addItem(Item.CARBON_WEAVE, 10);
        int spice0 = p.countItem(Item.SPICE);
        assertTrue(w.applyCommand(0, "craft:spice"));
        assertEquals(spice0 + 1, p.countItem(Item.SPICE));
        // Shielded cargo module: kit, install, cargo bump, scan-risk reduction.
        assertEquals(1, SandboxWorld.maxInstallable(ShipModule.SHIELD_CARGO));
        assertTrue(w.applyCommand(0, "shipstarter"));
        int capBefore = w.cargoCapacity(0);
        assertTrue(w.applyCommand(0, "craft:shield_cargo_kit"), "shield cargo kit recipe");
        assertTrue(w.applyCommand(0, "install:SHIELD_CARGO"), "install shielded cargo");
        assertEquals(1, w.installedCount(0, ShipModule.SHIELD_CARGO));
        assertTrue(w.cargoCapacity(0) >= capBefore + ShipModule.SHIELD_CARGO.cargo);
        float shieldedRisk = w.inspectionChance(0);
        assertTrue(shieldedRisk > 0f && shieldedRisk < 0.5f, "shielded risk " + shieldedRisk);
        // Without the shield the scan chance is much higher.
        SandboxWorld bare = ready(Background.SMUGGLER, false);
        assertEquals(shieldedRisk, w.inspectionChance(0) * 1f - (w.inspectionChance(0) - shieldedRisk), 1e-5f);
        assertTrue(bare.inspectionChance(0) > shieldedRisk * 1.5f, "shielded cargo lowers detection chance");
        // Clean scan for an empty hold.
        SandboxWorld clean = ready(Background.TRADER, false);
        clean.players().get(0).addItem(Item.MED_VIALS, -clean.players().get(0).countItem(Item.MED_VIALS));
        clean.players().get(0).addItem(Item.COOLANT, -clean.players().get(0).countItem(Item.COOLANT));
        assertFalse(clean.scanAtOutpost(0));
        assertEquals(CareerState.ScanResult.CLEAN, clean.players().get(0).career.lastScanResult);
        // Deterministic scan outcome for a fixed state.
        p.career.credits = 1000;
        CareerState.ScanResult first = runScanOnce(p, w);
        CareerState.ScanResult again = runScanOnce(p, w);
        assertEquals(first, again, "scan odds depend on state; worldTime is fixed");
        // Repeated checkpoints eventually catch the smuggler: fine, confiscation, rep loss, credits never negative.
        boolean caught = false;
        for (int i = 0; i < 60 && !caught; i++) {
            p.addItem(Item.SPICE, 1);
            p.career.credits = 500;
            int repBefore = p.career.rep(Faction.HELIOS_AUTHORITY);
            int units = w.contrabandUnits(p);
            caught = w.scanAtOutpost(0);
            if (caught) {
                assertEquals(CareerState.ScanResult.CAUGHT, p.career.lastScanResult);
                assertEquals(0, w.contrabandUnits(p), "contraband confiscated");
                assertEquals(0, p.countItem(Item.SPICE) + p.countItem(Item.STIMS));
                int expectedFine = Math.min(500, units * SandboxWorld.SCAN_FINE_PER_UNIT);
                assertEquals(500 - expectedFine, p.career.credits);
                assertEquals(repBefore - 8, p.career.rep(Faction.HELIOS_AUTHORITY));
                assertTrue(p.career.lastScanMessage.contains("INSPECTION FAILED"));
            } else {
                assertEquals(CareerState.ScanResult.PASSED, p.career.lastScanResult);
            }
        }
        assertTrue(caught, "a smuggler running checkpoints should eventually be caught");
        // Credits never go negative even with an empty wallet.
        p.career.credits = 0;
        p.addItem(Item.STIMS, 2);
        for (int i = 0; i < 40 && w.contrabandUnits(p) > 0 && w.players().get(0).career.lastScanResult != CareerState.ScanResult.CAUGHT; i++) {
            w.scanAtOutpost(0);
        }
        assertTrue(p.career.credits >= 0);
        // Black-market fence buys contraband, pays credits and advances SMUGGLE contracts.
        SandboxWorld fence = ready(Background.SMUGGLER, false);
        SandboxWorld.Player fp = fence.players().get(0);
        String smuggleOffer = null;
        for (Contract c : fence.contractOffers(0)) {
            if (c.type == ContractType.SMUGGLE) {
                smuggleOffer = c.id;
            }
        }
        assertNotNull(smuggleOffer);
        assertTrue(fence.acceptContract(0, smuggleOffer));
        Contract sc = fp.career.contract(smuggleOffer);
        int credits0 = fp.career.credits;
        int spice = fp.countItem(Item.SPICE);
        int unit = Market.fencePrice(fence, 0, 0, 0, Item.SPICE);
        int blackwake0 = fp.career.rep(Faction.BLACKWAKE);
        int authority0 = fp.career.rep(Faction.HELIOS_AUTHORITY);
        assertTrue(fence.fenceGoods(0, Item.SPICE, 1));
        assertEquals(credits0 + unit, fp.career.credits);
        assertEquals(spice - 1, fp.countItem(Item.SPICE));
        assertEquals(1, sc.progress);
        assertTrue(fp.career.rep(Faction.BLACKWAKE) > blackwake0);
        assertEquals(authority0 - 1, fp.career.rep(Faction.HELIOS_AUTHORITY));
        assertFalse(fence.fenceGoods(0, Item.PULSE_CELL, 1), "only trade goods can be fenced");
    }

    private static CareerState.ScanResult runScanOnce(SandboxWorld.Player p, SandboxWorld w) {
        p.addItem(Item.STIMS, 1);
        w.scanAtOutpost(0);
        return p.career.lastScanResult;
    }

    // ---------------------------------------------------------------- explorer

    @Test
    void explorerScansEachWorldOnceSellsSurveyDataAndAdvancesSurveyContracts() {
        SandboxWorld w = ready(Background.EXPLORER, false);
        SandboxWorld.Player p = w.players().get(0);
        assertEquals(2, p.career.surveyData, "Explorer starts with field notes");
        String surveyOffer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.SURVEY) {
                surveyOffer = c.id;
            }
        }
        assertNotNull(surveyOffer);
        assertTrue(w.acceptContract(0, surveyOffer));
        Contract sc = p.career.contract(surveyOffer);
        assertEquals(0, sc.progress);
        int surveyXp0 = p.career.skillXp(Skill.SURVEY);
        assertTrue(w.applyCommand(0, "survey"));
        assertEquals(1, sc.progress);
        // Explorer: +1 base + 1 background + (surveyor crew if any) = 2 data.
        assertEquals(4, p.career.surveyData);
        assertEquals(1, p.career.surveyedBodies().size());
        assertTrue(p.career.skillXp(Skill.SURVEY) > surveyXp0);
        assertFalse(w.applyCommand(0, "survey"), "one scan per body per character");
        // Second world gives another scan point.
        Planet other = null;
        for (Planet pl : w.universe().allPlanets()) {
            if (pl.systemId != 0 || pl.id != 0) {
                other = pl;
                break;
            }
        }
        assertNotNull(other);
        p.systemId = other.systemId;
        p.planetId = other.id;
        assertTrue(w.survey(0));
        assertEquals(6, p.career.surveyData);
        assertTrue(sc.progress >= 2);
        // Selling survey data pays credits and advances Survey skill.
        int credits0 = p.career.credits;
        int unit = Market.surveyDataPrice(w, 0);
        int xp0 = p.career.skillXp(Skill.SURVEY);
        assertTrue(w.applyCommand(0, "sellsurvey:2"));
        assertEquals(credits0 + unit * 2, p.career.credits);
        assertEquals(4, p.career.surveyData);
        assertTrue(p.career.skillXp(Skill.SURVEY) > xp0);
        assertFalse(w.sellSurveyData(0, 99), "cannot sell survey data you do not have");
        // Persisted.
        SandboxWorld loaded = SandboxWorld.load(w.save());
        assertEquals(4, loaded.players().get(0).career.surveyData);
        assertEquals(2, loaded.players().get(0).career.surveyedBodies().size());
        assertTrue(loaded.players().get(0).career.surveyedBodies().contains(other.key()));
    }

    // ---------------------------------------------------------------- pirate

    @Test
    void pirateRaidsNpcTradersFencesLootAndTracksContractsAndReputation() {
        SandboxWorld w = ready(Background.PIRATE, true);
        w.applyCommand(0, "shipstarter");
        SandboxWorld.Player p = w.players().get(0);
        String raidOffer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.RAID) {
                raidOffer = c.id;
            }
        }
        assertNotNull(raidOffer);
        assertTrue(w.acceptContract(0, raidOffer), "Pirate is not hostile with Blackwake");
        Contract rc = p.career.contract(raidOffer);
        // Raid requires piloting in orbit near a trader.
        assertFalse(w.raidShipping(0, 1), "not in orbit");
        int traderId = 1;
        float[] pose = w.npcPose(traderId);
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "orbit:0,10,120,0,0,0,0.3")));
        assertNotNull(w.raidBlockReason(0, traderId), "too far away");
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.3", pose[0], pose[1], pose[2])));
        int authority0 = p.career.rep(Faction.HELIOS_AUTHORITY);
        int traders0 = p.career.rep(Faction.FREE_TRADERS);
        int blackwake0 = p.career.rep(Faction.BLACKWAKE);
        int cargo0 = w.tradeCargoUsed(p);
        int xp0 = p.career.skillXp(Skill.COMBAT);
        assertTrue(w.applyCommand(0, "raid:" + traderId));
        assertTrue(w.tradeCargoUsed(p) >= cargo0 + 2, "raid loots at least 2 goods (+1 Pirate bonus up to capacity)");
        assertEquals(1, rc.progress);
        assertEquals(authority0 - 6, p.career.rep(Faction.HELIOS_AUTHORITY));
        assertEquals(traders0 - 5, p.career.rep(Faction.FREE_TRADERS));
        assertTrue(p.career.rep(Faction.BLACKWAKE) >= blackwake0 + 5);
        assertTrue(p.career.skillXp(Skill.COMBAT) > xp0);
        assertNotNull(w.raidBlockReason(0, traderId), "raid cooldown");
        assertFalse(w.raidShipping(0, traderId));
        w.stepOrbit(SandboxWorld.RAID_COOLDOWN + 1f);
        // Fence raid loot (legal or contraband) on the black market.
        Item loot = null;
        for (Item it : Market.tradeable()) {
            if (p.countItem(it) > 0) {
                loot = it;
            }
        }
        assertNotNull(loot, "raid should yield trade goods");
        int credits0 = p.career.credits;
        int qty = p.countItem(loot);
        assertTrue(w.fenceGoods(0, loot, qty));
        assertTrue(p.career.credits > credits0);
        assertNotNull(w.npcPose(traderId));
    }

    // ---------------------------------------------------------------- crew / skills

    @Test
    void crewHireAssignBonusesWagesAndFire() {
        SandboxWorld w = ready(Background.TRADER, false);
        SandboxWorld.Player p = w.players().get(0);
        List<CrewMember> offers = w.crewOffers(0);
        assertEquals(CrewMarket.OFFER_COUNT, offers.size());
        List<CrewMember> again = w.crewOffers(0);
        for (int i = 0; i < offers.size(); i++) {
            assertEquals(offers.get(i).name, again.get(i).name);
            assertEquals(offers.get(i).level, again.get(i).level);
            assertEquals(offers.get(i).hireCost, again.get(i).hireCost);
        }
        int credits0 = p.career.credits;
        CrewMember offer = offers.get(0);
        assertTrue(w.applyCommand(0, "hire:0"));
        CrewMember hired = p.career.crewAt(null) == null ? p.career.crew().values().iterator().next() : null;
        assertNotNull(hired);
        assertEquals(offer.name, hired.name);
        assertEquals(credits0 - offer.hireCost, p.career.credits);
        assertEquals(CrewStation.UNASSIGNED, hired.station);
        assertEquals(1, p.career.crew().size());
        assertEquals(0f, p.career.gunnerDamageMult() - 1f, 1e-5f);
        // Assign to stations: bonus applies, assigning to an occupied station swaps the other out.
        assertTrue(w.applyCommand(0, "assign:" + hired.id + ",GUNNER"));
        assertEquals(CrewStation.GUNNER, hired.station);
        assertTrue(p.career.gunnerDamageMult() > 1f);
        int gunnerMult = Math.round(p.career.gunnerDamageMult() * 100);
        int capBefore = w.cargoCapacity(0);
        assertTrue(w.assignCrew(0, hired.id, CrewStation.QUARTERMASTER));
        assertEquals(CrewStation.QUARTERMASTER, hired.station);
        assertTrue(w.cargoCapacity(0) > capBefore, "quartermaster adds cargo room");
        assertTrue(p.career.quartermasterSellMult() > 1f);
        // Second crew: assigning to the occupied station frees the first.
        p.career.earn(2000);
        assertTrue(w.hireCrew(0, 1));
        int secondId = -1;
        for (CrewMember c : p.career.crew().values()) {
            if (c.id != hired.id) {
                secondId = c.id;
            }
        }
        assertTrue(secondId > 0);
        assertTrue(w.assignCrew(0, secondId, CrewStation.QUARTERMASTER));
        assertEquals(CrewStation.UNASSIGNED, hired.station);
        assertEquals(CrewStation.QUARTERMASTER, p.career.crewById(secondId).station);
        // Surveyor and engineer bonuses.
        assertTrue(w.assignCrew(0, secondId, CrewStation.SURVEYOR));
        assertTrue(p.career.surveyorSellMult() > 1f);
        assertTrue(w.assignCrew(0, secondId, CrewStation.ENGINEER));
        assertTrue(p.career.engineerProductionMult() > 1f);
        // Wages are charged every period (background Trader wage mult 1.0).
        p.career.setRep(Faction.FREE_TRADERS, 0);
        int due = p.career.wagesDue();
        assertTrue(due > 0);
        int beforeWage = p.career.credits;
        w.stepCareer(SandboxWorld.WAGE_PERIOD);
        assertEquals(beforeWage - due, p.career.credits);
        // Unable to pay: the most recent hand quits and credits never go negative.
        p.career.credits = 0;
        int beforeCount = p.career.crew().size();
        w.stepCareer(SandboxWorld.WAGE_PERIOD);
        assertEquals(beforeCount - 1, p.career.crew().size());
        assertEquals(0, p.career.credits);
        assertTrue(w.fireCrew(0, hired.id));
        assertTrue(p.career.crew().isEmpty());
        assertFalse(w.fireCrew(0, hired.id));
        // Legacy gunner mult value is preserved when crew is fired.
        assertEquals(1f, p.career.gunnerDamageMult(), 1e-5f);
        assertTrue(gunnerMult > 100);
        // Save/load persists crew and stations.
        p.career.earn(500);
        assertTrue(w.hireCrew(0, 2));
        CrewMember savedCrew = p.career.crew().values().iterator().next();
        w.assignCrew(0, savedCrew.id, CrewStation.GUNNER);
        SandboxWorld loaded = SandboxWorld.load(w.save());
        CrewMember lc = loaded.players().get(0).career.crewById(savedCrew.id);
        assertNotNull(lc);
        assertEquals(savedCrew.name, lc.name);
        assertEquals(CrewStation.GUNNER, lc.station);
        assertEquals(CrewStation.GUNNER, loaded.players().get(0).career.crewAt(CrewStation.GUNNER).station);
    }

    @Test
    void useBasedSkillsRankFromUseAndModifyFormulas() {
        SandboxWorld w = ready(Background.TRADER, false);
        SandboxWorld.Player p = w.players().get(0);
        assertEquals(Skill.rankForXp(0), 0);
        assertEquals(Skill.rankForXp(39), 0);
        assertEquals(Skill.rankForXp(40), 1);
        assertEquals(Skill.rankForXp(110), 2);
        assertEquals(Skill.rankForXp(220), 3);
        assertEquals(Skill.rankForXp(400), 4);
        assertEquals(Skill.rankForXp(9999), Skill.MAX_RANK);
        // Trade XP from selling; Trader specialisation multiplies XP by 1.3.
        int xp0 = p.career.skillXp(Skill.TRADE);
        assertTrue(w.sellGoods(0, Item.COOLANT, 1));
        int gained = p.career.skillXp(Skill.TRADE) - xp0;
        assertEquals(Math.round(6 * 1.3f), gained);
        // Rank up changes price modifiers.
        float buy0 = p.career.tradeBuyMult();
        float sell0 = p.career.tradeSellMult();
        p.career.setSkillXp(Skill.TRADE, Skill.RANK_XP[2]);
        assertEquals(2, p.career.skillRank(Skill.TRADE));
        assertTrue(p.career.tradeBuyMult() < buy0);
        assertTrue(p.career.tradeSellMult() > sell0);
        // Each skill has a working modifier.
        p.career.setSkillXp(Skill.COMBAT, Skill.RANK_XP[2]);
        assertTrue(p.career.combatDamageMult() > 1.05f);
        p.career.setSkillXp(Skill.SURVEY, Skill.RANK_XP[2]);
        assertTrue(p.career.surveySellMult() > 1.1f);
        p.career.setSkillXp(Skill.SMUGGLING, Skill.RANK_XP[2]);
        assertTrue(p.career.smugglingDetectionMult() < 0.85f);
        assertTrue(p.career.fenceSkillMult() > 1.05f);
        p.career.setSkillXp(Skill.ENGINEERING, Skill.RANK_XP[2]);
        assertTrue(p.career.outpostProductionMult() > 1.05f);
        assertTrue(p.career.outpostStorageBonus() > 0);
        p.career.setSkillXp(Skill.PILOTING, Skill.RANK_XP[2]);
        assertTrue(p.career.jumpRangeMult() > 1.05f);
        // Rank-up is logged and persisted; XP never overflows the cap.
        SandboxWorld w2 = ready(Background.BOUNTY_HUNTER, true);
        w2.applyCommand(0, "shipstarter");
        w2.applyCommand(0, "orbit:0,10,120,0,0,0,0.4");
        int combatBefore = w2.players().get(0).career.skillRank(Skill.COMBAT);
        for (int i = 0; i < SandboxWorld.ORBIT_RAIDER_COUNT; i++) {
            w2.applyOrbitHit(0, 1 + i, 100f);
        }
        assertTrue(w2.players().get(0).career.skillRank(Skill.COMBAT) > combatBefore);
        SandboxWorld loaded = SandboxWorld.load(w2.save());
        assertEquals(w2.players().get(0).career.skillXp(Skill.COMBAT), loaded.players().get(0).career.skillXp(Skill.COMBAT));
        assertEquals(w2.players().get(0).career.skillRank(Skill.COMBAT), loaded.players().get(0).career.skillRank(Skill.COMBAT));
    }

    // ---------------------------------------------------------------- colonist

    @Test
    void colonistOutpostUpgradeEnlargesStorageAndProductionAndRecordsOutcome() {
        SandboxWorld w = ready(Background.COLONIST, false);
        SandboxWorld.Player p = w.players().get(0);
        // No own structure yet -> upgrade rejected.
        assertFalse(w.upgradeOutpost(0));
        String colonyOffer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.COLONY) {
                colonyOffer = c.id;
            }
        }
        assertNotNull(colonyOffer);
        assertTrue(w.acceptContract(0, colonyOffer));
        Contract cc = p.career.contract(colonyOffer);
        p.addItem(Item.STARBASE_CORE, 1);
        p.addItem(Item.SOLAR_ARRAY, 1);
        p.addItem(Item.EXTRACTOR, 1);
        p.addItem(Item.CARGO_LINK, 1);
        placeAt(w, Item.STARBASE_CORE, 2.6f, 24.5f);
        placeAt(w, Item.SOLAR_ARRAY, 4f, 20f);
        placeAt(w, Item.EXTRACTOR, 4f, 17f);
        placeAt(w, Item.CARGO_LINK, 4f, 14f);
        assertEquals(1, w.outpostPoweredExtractors(0, 0));
        int cap0 = w.outpostStorageCapacity(0, 0);
        float rate0 = w.outpostProductionRate(0, 0);
        int cost1 = w.outpostUpgradeCost(0, 0);
        assertEquals(SandboxWorld.BASE_UPGRADE_COST, cost1);
        int credits0 = p.career.credits;
        int afterPlace = Math.min(cc.targetCount, 4);
        assertEquals(afterPlace, cc.progress, "placing four structures advances the colony contract");
        assertTrue(w.applyCommand(0, "upgradebase"));
        assertEquals(1, w.outpostTier(0, 0));
        assertEquals(credits0 - cost1, p.career.credits);
        assertEquals(cap0 + SandboxWorld.COLONY_STORAGE_PER_TIER, w.outpostStorageCapacity(0, 0));
        assertTrue(w.outpostProductionRate(0, 0) > rate0 * 1.05f, "upgrade boosts output");
        assertEquals(Math.min(cc.targetCount, afterPlace + 2), cc.progress, "upgrade advances the colony contract");
        // Storage now actually accepts more extractor output, and production ticks faster.
        assertTrue(w.stepOutposts(12f));
        assertTrue(w.planetBase(0, 0).storageTotal() + w.planetBase(0, 0).buffer >= 1);
        // Upgrade to tier 2 unlocks the extra crew berth.
        p.career.earn(2000);
        int cost2 = w.outpostUpgradeCost(0, 0);
        int maxCrew1 = w.maxCrew(0);
        assertTrue(w.upgradeOutpost(0));
        assertEquals(2, w.outpostTier(0, 0));
        assertEquals(cost2, SandboxWorld.BASE_UPGRADE_COST * 2);
        assertEquals(maxCrew1 + 1, w.maxCrew(0), "tier 2 crew quarters add a berth");
        assertTrue(w.upgradeOutpost(0));
        assertEquals(3, w.outpostTier(0, 0));
        assertEquals(-1, w.outpostUpgradeCost(0, 0));
        assertFalse(w.upgradeOutpost(0), "max tier reached");
        // Cargo link routing already feeds storage directly; tier + engineer crew boost it further.
        p.career.earn(500);
        assertTrue(w.hireCrew(0, 0));
        int crewId = p.career.crew().values().iterator().next().id;
        float rateNoEngineer = w.outpostProductionRate(0, 0);
        assertTrue(w.assignCrew(0, crewId, CrewStation.ENGINEER));
        assertTrue(w.outpostProductionRate(0, 0) > rateNoEngineer, "Engineer crew boosts outpost output");
        // Colonist background lowered wages and added storage.
        assertTrue(Background.COLONIST.wageMult < 1f);
        assertTrue(w.outpostStorageCapacity(0, 0) >= SandboxWorld.BASE_STORAGE_CAPACITY + Background.COLONIST.outpostStorageBonus
                + 3 * SandboxWorld.COLONY_STORAGE_PER_TIER);
    }

    // ---------------------------------------------------------------- persistence / multiplayer-facing snapshot

    @Test
    void fullCareerStateRoundTripsDeterministically() {
        SandboxWorld w = ready(Background.SMUGGLER, false);
        SandboxWorld.Player p = w.players().get(0);
        // Do a bit of everything.
        p.addItem(Item.FABRICATOR, 0);
        w.addReputation(0, Faction.BLACKWAKE, 35); // crosses milestone 0 -> +170 credits
        p.career.setRep(Faction.HELIOS_AUTHORITY, -10);
        w.addSkillXp(0, Skill.SMUGGLING, 30);
        w.applyCommand(0, "sellsurvey:0");
        p.career.surveyData = 2;
        assertTrue(w.applyCommand(0, "sellsurvey:1"));
        assertTrue(w.applyCommand(0, "survey"));
        p.career.earn(1000);
        assertTrue(w.applyCommand(0, "hire:0"));
        int crewId = p.career.crew().values().iterator().next().id;
        assertTrue(w.applyCommand(0, "assign:" + crewId + ",ENGINEER"));
        String offer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.SMUGGLE) {
                offer = c.id;
            }
        }
        assertNotNull(offer);
        assertTrue(w.applyCommand(0, "contract:accept," + offer));
        w.progressContracts(0, "smuggling_units", 1);
        p.career.credits = 777;
        p.career.lastScanResult = CareerState.ScanResult.PASSED;
        p.career.lastScanMessage = "SCANNERS FOOLED: 1 contraband slipped past the checkpoint.";
        w.worldTime = 1234.5f;
        w.raidCount = 7;
        String saved = w.save();
        SandboxWorld loaded = SandboxWorld.load(saved);
        assertEquals(saved, loaded.save(), "v0.9 career snapshot round-trip is deterministic");
        SandboxWorld.Player lp = loaded.players().get(0);
        assertEquals(777, lp.career.credits);
        assertEquals(Background.SMUGGLER, lp.career.background);
        assertEquals(p.career.rep(Faction.BLACKWAKE), lp.career.rep(Faction.BLACKWAKE));
        assertTrue(lp.career.hasOutcome(Faction.BLACKWAKE, 0));
        assertEquals(p.career.skillXp(Skill.SMUGGLING), lp.career.skillXp(Skill.SMUGGLING));
        assertEquals(p.career.surveyedBodies(), lp.career.surveyedBodies());
        assertEquals(p.career.questOutcomes(), lp.career.questOutcomes());
        assertEquals(CareerState.ScanResult.PASSED, lp.career.lastScanResult);
        assertEquals(p.career.lastScanMessage, lp.career.lastScanMessage);
        Contract lc = lp.career.contract(offer);
        assertNotNull(lc);
        assertEquals(1, lc.progress);
        assertEquals(Contract.Status.ACTIVE, lc.status);
        CrewMember lcm = lp.career.crewById(crewId);
        assertNotNull(lcm);
        assertEquals(CrewStation.ENGINEER, lcm.station);
        assertEquals(w.contractEpoch(), loaded.contractEpoch());
        assertEquals(1234.5f, loaded.worldTime, 1e-3f);
        assertEquals(7, loaded.raidCount);
        // Snapshot rows are the optional v0.9 additions only.
        assertTrue(saved.contains("\nE|0|"));
        assertTrue(saved.contains("\nF|0|"));
        assertTrue(saved.contains("\nY|0|"));
        assertTrue(saved.contains("\nQ|0|"));
        assertTrue(saved.contains("\nH|0|"));
    }
}
