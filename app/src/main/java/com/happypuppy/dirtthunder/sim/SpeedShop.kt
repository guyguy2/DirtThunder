package com.happypuppy.dirtthunder.sim

data class ShopTransactionResult(
    val purchased: Boolean,
    val newCash: Int,
    val newNitroStock: Int,
    val newStatLevel: Int,
)

/**
 * Pure-Kotlin 5-stat Speed Shop economy rules.
 */
object SpeedShop {

    fun nextUpgradeCost(stat: UpgradeStat, upgrades: TruckUpgrades): Int? {
        if (stat == UpgradeStat.NITRO) return Tuning.NITRO_SHOP_COST
        val current = upgrades.levelOf(stat)
        if (current >= Tuning.MAX_UPGRADE_LEVEL) return null
        return Tuning.UPGRADE_COSTS[current]
    }

    fun canAfford(stat: UpgradeStat, cash: Int, upgrades: TruckUpgrades, nitroStock: Int): Boolean {
        if (stat == UpgradeStat.NITRO) {
            return nitroStock < Tuning.NITRO_MAX_STOCK && cash >= Tuning.NITRO_SHOP_COST
        }
        val cost = nextUpgradeCost(stat, upgrades) ?: return false
        return cash >= cost
    }

    fun purchase(
        stat: UpgradeStat,
        cash: Int,
        upgrades: TruckUpgrades,
        nitroStock: Int,
    ): ShopTransactionResult {
        if (stat == UpgradeStat.NITRO) {
            if (nitroStock >= Tuning.NITRO_MAX_STOCK || cash < Tuning.NITRO_SHOP_COST) {
                return ShopTransactionResult(false, cash, nitroStock, nitroStock)
            }
            val nextNitro = (nitroStock + 1).coerceAtMost(Tuning.NITRO_MAX_STOCK)
            return ShopTransactionResult(
                purchased = true,
                newCash = cash - Tuning.NITRO_SHOP_COST,
                newNitroStock = nextNitro,
                newStatLevel = nextNitro,
            )
        }

        val current = upgrades.levelOf(stat)
        if (current >= Tuning.MAX_UPGRADE_LEVEL) {
            return ShopTransactionResult(false, cash, nitroStock, current)
        }
        val cost = Tuning.UPGRADE_COSTS[current]
        if (cash < cost) {
            return ShopTransactionResult(false, cash, nitroStock, current)
        }

        val next = current + 1
        when (stat) {
            UpgradeStat.TOP_SPEED -> upgrades.topSpeed = next
            UpgradeStat.ACCEL -> upgrades.accel = next
            UpgradeStat.TIRES -> upgrades.tires = next
            UpgradeStat.SHOCKS -> upgrades.shocks = next
            UpgradeStat.NITRO -> Unit
        }
        return ShopTransactionResult(
            purchased = true,
            newCash = cash - cost,
            newNitroStock = nitroStock,
            newStatLevel = next,
        )
    }

    fun formatCash(amount: Int): String {
        return if (amount >= 1000) {
            val k = amount / 1000
            "$$k" + "K"
        } else {
            "$$amount"
        }
    }
}
