package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.happypuppy.dirtthunder.sim.TruckArchetype
import com.happypuppy.dirtthunder.sim.UpgradeStat

/**
 * Loads and owns all 16-bit sprites, backdrop, and branding textures.
 * Disposes every texture deterministically in dispose().
 */
class DirtSprites {
    lateinit var bgNightStadium: Texture
    lateinit var truckRed: Texture
    lateinit var truckSteel: Texture
    lateinit var truckBlue: Texture
    lateinit var truckAmber: Texture
    lateinit var pickupCash: Texture
    lateinit var pickupNitro: Texture
    lateinit var propTireStack: Texture
    lateinit var propFlagArch: Texture
    lateinit var iconShopSpeed: Texture
    lateinit var iconShopAccel: Texture
    lateinit var iconShopTires: Texture
    lateinit var iconShopShocks: Texture
    lateinit var iconShopNitro: Texture
    lateinit var happyPuppyLogo: Texture
    lateinit var stadiumCrowdTier: Texture
    lateinit var stadiumWallBanners: Texture

    private val all = ArrayList<Texture>(18)

    fun load() {
        bgNightStadium = loadTex("sprites/bg_night_stadium.png")
        truckRed = loadTex("sprites/truck_red.png")
        truckSteel = loadTex("sprites/truck_steel.png")
        truckBlue = loadTex("sprites/truck_blue.png")
        truckAmber = loadTex("sprites/truck_amber.png")
        pickupCash = loadTex("sprites/pickup_cash.png")
        pickupNitro = loadTex("sprites/pickup_nitro.png")
        propTireStack = loadTex("sprites/prop_tire_stack.png")
        propFlagArch = loadTex("sprites/prop_flag_arch.png")
        iconShopSpeed = loadTex("sprites/icon_shop_speed.png")
        iconShopAccel = loadTex("sprites/icon_shop_accel.png")
        iconShopTires = loadTex("sprites/icon_shop_tires.png")
        iconShopShocks = loadTex("sprites/icon_shop_shocks.png")
        iconShopNitro = loadTex("sprites/icon_shop_nitro.png")
        happyPuppyLogo = loadTex("sprites/happy_puppy_logo.png")
        stadiumCrowdTier = loadTex("sprites/stadium_crowd_tier.png", repeatU = true)
        stadiumWallBanners = loadTex("sprites/stadium_wall_banners.png", repeatU = true)
    }

    private fun loadTex(path: String, repeatU: Boolean = false): Texture {
        val tex = Texture(Gdx.files.internal(path))
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        if (repeatU) {
            tex.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.ClampToEdge)
        }
        all.add(tex)
        return tex
    }

    fun truckTexture(archetype: TruckArchetype): Texture = when (archetype) {
        TruckArchetype.PLAYER_RED -> truckRed
        TruckArchetype.STEEL_ACE -> truckSteel
        TruckArchetype.COBALT_BRAWLER -> truckBlue
        TruckArchetype.AMBER_DRIFTER -> truckAmber
    }

    fun shopIcon(stat: UpgradeStat): Texture = when (stat) {
        UpgradeStat.TOP_SPEED -> iconShopSpeed
        UpgradeStat.ACCEL -> iconShopAccel
        UpgradeStat.TIRES -> iconShopTires
        UpgradeStat.SHOCKS -> iconShopShocks
        UpgradeStat.NITRO -> iconShopNitro
    }

    fun dispose() {
        for (t in all) {
            t.dispose()
        }
        all.clear()
    }
}
