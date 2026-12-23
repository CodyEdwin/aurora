package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShipPowerTest {
    @Test
    void balancedDefaultIsIdentityAndCapacityFollowsReactorSurplus() {
        ShipBlueprint bp = ShipBlueprint.starterShip();
        ShipBlueprint.Stats st = bp.stats();
        assertEquals(0f, st.powerMargin, 1e-3f);
        ShipPower p = ShipPower.forBlueprint(bp);
        assertEquals(ShipPower.BASE_CAPACITY, p.capacity(), "starter reactor carries exactly the 8 balanced pips");
        assertEquals(2, p.pips(ShipPower.Channel.ENG));
        assertEquals(2, p.pips(ShipPower.Channel.WPN));
        assertEquals(2, p.pips(ShipPower.Channel.SHD));
        assertEquals(2, p.pips(ShipPower.Channel.GRAV));
        assertEquals(8, p.totalUsed());
        assertEquals(0, p.free());
        // Identity calibration preserves every v0.6 balance number.
        assertEquals(1f, p.speedMult(), 1e-6f);
        assertEquals(1f, p.boostMult(), 1e-6f);
        assertEquals(1f, p.boostDrainMult(), 1e-6f);
        assertTrue(p.weaponsOnline());
        assertEquals(1f, p.fireRateMult(), 1e-6f);
        assertEquals(1f, p.damageMult(), 1e-6f);
        assertEquals(1f, p.shieldCapacityMult(), 1e-6f);
        assertEquals(1f, p.shieldRegenMult(), 1e-6f);
        assertEquals(0.08f, p.gravRatePerSec(), 1e-6f);
        assertEquals(12.5f, p.gravChargeSeconds(), 1e-4f);
        // More reactor margin grants reserve pips, capped at +4.
        ShipBlueprint big = ShipBlueprint.starterShip();
        big.place(2, 0, 0, ShipModule.POWER, null, true);
        big.place(-2, 0, 0, ShipModule.POWER, null, true);
        assertTrue(ShipPower.capacityFor(big.stats()) > p.capacity());
        assertEquals(ShipPower.BASE_CAPACITY + ShipPower.BONUS_CAP,
                ShipPower.capacityFor(new ShipBlueprint.Stats(100f, 0f, 0f, 0f, 0f, 0f, 0f, 500f, 0f, 0, 1, 0)));
    }

    @Test
    void allocationClampsCapacityAndChannelsDeterministically() {
        ShipPower p = new ShipPower(8, 2, 2, 2, 2);
        assertFalse(p.canIncrease(ShipPower.Channel.ENG), "all 8 pips already allocated");
        assertFalse(p.adjust(ShipPower.Channel.ENG, 1));
        assertTrue(p.adjust(ShipPower.Channel.ENG, -1));
        assertEquals(1, p.pips(ShipPower.Channel.ENG));
        assertEquals(1, p.free());
        assertTrue(p.adjust(ShipPower.Channel.WPN, 1));
        assertEquals(3, p.pips(ShipPower.Channel.WPN));
        // Cannot exceed MAX_PER_CHANNEL even with spare capacity.
        ShipPower roomy = new ShipPower(16, 4, 2, 2, 2);
        assertFalse(roomy.canIncrease(ShipPower.Channel.ENG));
        assertFalse(roomy.adjust(ShipPower.Channel.ENG, 1));
        assertFalse(roomy.adjust(ShipPower.Channel.ENG, -1) && false);
        // Negative / over-cap / over-channel wire values are normalized or rejected.
        ShipPower clipped = new ShipPower(8, 9, -3, 4, 4);
        assertTrue(clipped.totalUsed() <= 8);
        assertTrue(clipped.pips(ShipPower.Channel.ENG) <= 4);
        assertTrue(clipped.pips(ShipPower.Channel.WPN) >= 0);
        ShipPower wire = new ShipPower(9, 2, 2, 2, 2);
        assertFalse(wire.applyRaw(-1, 2, 2, 2), "negative rejected");
        assertFalse(wire.applyRaw(5, 2, 2, 2), "over-channel rejected");
        assertFalse(wire.applyRaw(3, 3, 3, 3), "over-capacity rejected");
        assertTrue(wire.applyRaw(3, 2, 2, 2));
        assertEquals(3, wire.pips(ShipPower.Channel.ENG));
        assertFalse(wire.applyRaw(3, 2, 2, 2), "unchanged allocation reports false");
        // setPips trims other channels when over capacity.
        ShipPower trim = new ShipPower(8, 0, 0, 0, 0);
        assertTrue(trim.setPips(ShipPower.Channel.ENG, 4));
        assertTrue(trim.setPips(ShipPower.Channel.WPN, 4));
        assertTrue(trim.setPips(ShipPower.Channel.SHD, 4));
        assertEquals(8, trim.totalUsed());
        // Serialization round-trip and malformed fallback.
        ShipPower parsed = ShipPower.parse(wire.serialize(), 9);
        assertEquals(wire, parsed);
        assertEquals(new ShipPower(9, 2, 2, 2, 2), ShipPower.parse("garbage", 9));
        assertEquals(wire, wire.copy());
        assertTrue(wire.summary().contains("ENG 3"));
        // Capacity changes (installing a reactor) keep usage legal.
        wire.setCapacity(6);
        assertTrue(wire.totalUsed() <= 6);
    }

    @Test
    void channelEffectsAreMonotonicAndZeroPipsHaveMeaning() {
        ShipPower low = new ShipPower(16, 0, 0, 0, 0);
        ShipPower mid = new ShipPower(16, 2, 2, 2, 2);
        ShipPower high = new ShipPower(16, 4, 4, 4, 4);
        assertTrue(low.speedMult() < mid.speedMult() && mid.speedMult() < high.speedMult());
        assertTrue(low.boostMult() < mid.boostMult() && mid.boostMult() < high.boostMult());
        assertTrue(low.boostDrainMult() > mid.boostDrainMult() && mid.boostDrainMult() > high.boostDrainMult());
        assertFalse(low.weaponsOnline());
        assertEquals(0f, low.fireRateMult(), 1e-6f);
        assertEquals(0f, low.damageMult(), 1e-6f);
        assertTrue(mid.fireRateMult() < high.fireRateMult());
        assertTrue(mid.damageMult() < high.damageMult());
        assertEquals(0f, low.shieldCapacityMult(), 1e-6f);
        assertEquals(0f, low.shieldRegenMult(), 1e-6f);
        assertTrue(mid.shieldCapacityMult() < high.shieldCapacityMult());
        assertTrue(mid.shieldRegenMult() < high.shieldRegenMult());
        assertEquals(0f, low.gravRatePerSec(), 1e-6f);
        assertEquals(Float.POSITIVE_INFINITY, low.gravChargeSeconds());
        assertTrue(mid.gravRatePerSec() < high.gravRatePerSec());
        // One-pip gradation stays below the balanced default and above zero.
        ShipPower one = new ShipPower(16, 1, 1, 1, 1);
        assertTrue(one.speedMult() < mid.speedMult());
        assertTrue(one.weaponsOnline() && one.fireRateMult() < 1f);
        assertTrue(one.shieldCapacityMult() > 0f && one.shieldCapacityMult() < 1f);
        assertTrue(one.gravRatePerSec() > 0f && one.gravRatePerSec() < mid.gravRatePerSec());
    }
}
