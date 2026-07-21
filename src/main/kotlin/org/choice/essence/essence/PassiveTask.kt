package org.choice.essence.essence

import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.choice.essence.Essence
import org.choice.essence.weapon.Card
import org.choice.essence.weapon.DragonChestplate
import org.choice.essence.weapon.HermesBoots
import org.choice.essence.weapon.Lunaris
import org.choice.essence.weapon.MinerHelmet
import kotlin.math.cos
import kotlin.math.sin
class PassiveTask : BukkitRunnable() {
    override fun run() {
        for (player in Bukkit.getOnlinePlayers()) {
            val type = EssenceType.fromPlayer(player)

            if (type != null) {
                if (!(type.blockWithElytra && player.inventory.chestplate.type == Material.ELYTRA)) {
                    for (passive in type.effectivePassives()) {
                        player.addPotionEffect(passive)
                    }
                    for (penalty in type.effectivePenalties()) {
                        player.addPotionEffect(penalty)
                    }
                }
            }

            if (HermesBoots.hasBoots(player)) {
                player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 100, 1, true, false, true))
            }

            if (DragonChestplate.hasChestplate(player)) {
                player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, 100, 0, true, false, true))
            }

            if (MinerHelmet.hasHelmet(player)) {
                player.addPotionEffect(PotionEffect(PotionEffectType.NIGHT_VISION, 250, 0, true, false, true))
            }

            val item = player.inventory.itemInMainHand
            val isCorrupted = (type != null && type.name.endsWith("_CORRUPTED")) ||
                (item.type != Material.AIR && Essence.isCorrupted(item))

            if (isCorrupted) {
                spawnCorruptedParticles(player)

                if (item.type != Material.AIR && Essence.isCorrupted(item)) {
                    val modelKey = getModelKey(item)
                    when (modelKey) {
                        Lunaris.MODEL_KEY -> {
                            player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 80, 2, true, false, true))
                        }
                        Card.MODEL_KEY -> {}
                    }
                }
            }
        }
    }

    private fun getModelKey(item: ItemStack): String? {
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return null
        return item.getData(DataComponentTypes.CUSTOM_MODEL_DATA)?.strings()?.firstOrNull()
    }

    private fun spawnCorruptedParticles(player: org.bukkit.entity.Player) {
        val world = player.world
        val base = player.location.clone().add(0.0, 0.5, 0.0)
        val heights = doubleArrayOf(0.0, 0.4, 0.8, 1.2, 1.6)
        val tick = System.currentTimeMillis() / 200.0
        for (h in heights) {
            val angle = tick + h * 2.0
            val x = 0.5 * cos(angle)
            val z = 0.5 * sin(angle)
            val pos = base.clone().add(x, h, z)
            world.spawnParticle(Particle.PORTAL, pos, 0, 0.0, 0.0, 0.0, 0.3)
            world.spawnParticle(Particle.DRAGON_BREATH, pos, 0, 0.0, 0.0, 0.0, 0.05)
        }
    }
}
