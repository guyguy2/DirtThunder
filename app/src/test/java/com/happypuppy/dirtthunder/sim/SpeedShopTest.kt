package com.happypuppy.dirtthunder.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedShopTest {

    @Test
    fun purchaseUpgradeDeductsExactCostAndRespectsMaxLevelCap() {
        val upgrades = TruckUpgrades()
        var cash = 300_000

        for (lvl in 0 until Tuning.MAX_UPGRADE_LEVEL) {
            val expectedCost = Tuning.UPGRADE_COSTS[lvl]
            assertEquals(expectedCost, SpeedShop.nextUpgradeCost(UpgradeStat.TOP_SPEED, upgrades))
            assertTrue(SpeedShop.canAfford(UpgradeStat.TOP_SPEED, cash, upgrades, 3))

            val res = SpeedShop.purchase(UpgradeStat.TOP_SPEED, cash, upgrades, 3)
            assertTrue(res.purchased)
            assertEquals(cash - expectedCost, res.newCash)
            assertEquals(lvl + 1, res.newStatLevel)
            assertEquals(lvl + 1, upgrades.topSpeed)
            cash = res.newCash
        }

        // Level 5 is maxed: further purchase must fail without charging
        assertNull(SpeedShop.nextUpgradeCost(UpgradeStat.TOP_SPEED, upgrades))
        assertFalse(SpeedShop.canAfford(UpgradeStat.TOP_SPEED, cash, upgrades, 3))
        val capped = SpeedShop.purchase(UpgradeStat.TOP_SPEED, cash, upgrades, 3)
        assertFalse(capped.purchased)
        assertEquals(cash, capped.newCash)
        assertEquals(Tuning.MAX_UPGRADE_LEVEL, upgrades.topSpeed)
    }

    @Test
    fun insufficientCashIsBlockedCleanly() {
        val upgrades = TruckUpgrades()
        val lowCash = Tuning.UPGRADE_COSTS[0] - 1
        assertFalse(SpeedShop.canAfford(UpgradeStat.TIRES, lowCash, upgrades, 3))
        val res = SpeedShop.purchase(UpgradeStat.TIRES, lowCash, upgrades, 3)
        assertFalse(res.purchased)
        assertEquals(lowCash, res.newCash)
        assertEquals(0, upgrades.tires)
    }

    @Test
    fun nitroPurchaseRespectsMaxStockLimit() {
        val upgrades = TruckUpgrades()
        var cash = 200_000
        var stock = Tuning.NITRO_MAX_STOCK - 1

        val ok = SpeedShop.purchase(UpgradeStat.NITRO, cash, upgrades, stock)
        assertTrue(ok.purchased)
        assertEquals(Tuning.NITRO_MAX_STOCK, ok.newNitroStock)
        assertEquals(cash - Tuning.NITRO_SHOP_COST, ok.newCash)
        cash = ok.newCash
        stock = ok.newNitroStock

        val blocked = SpeedShop.purchase(UpgradeStat.NITRO, cash, upgrades, stock)
        assertFalse(blocked.purchased)
        assertEquals(Tuning.NITRO_MAX_STOCK, blocked.newNitroStock)
        assertEquals(cash, blocked.newCash)
    }

    @Test
    fun antiSoftlockGuaranteesConsolationPayoutEveryHeat() {
        assertTrue("4th place payout must never be 0", Tuning.PODIUM_PAYOUTS[3] > 0)
        assertTrue(
            "Starting cash + 1 heat consolation can buy an upgrade",
            Tuning.STARTING_CASH + Tuning.PODIUM_PAYOUTS[3] >= Tuning.UPGRADE_COSTS[0],
        )
    }
}
