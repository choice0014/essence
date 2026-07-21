package org.choice.essence.weapon

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

object ForgedNetherStar {
    const val MODEL_KEY = "forged_nether_star"
    private val cooldowns = ConcurrentHashMap<UUID, Long>()
    private val cooldownTasks = ConcurrentHashMap<String, BukkitTask>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.NETHER_STAR)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&8&l단조된 네더의 별"))
            meta.lore(
                listOf(
                    Essence.legacy("&7네더의 힘이 깃든 강력한 별"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l스킬"),
                    Essence.legacy(" &f- &e우클릭 파동 &7(15초 쿨타임)"),
                    Essence.legacy(" &7  주변 10블록 적을 밀쳐냅니다"),
                )
            )
            meta.setUnbreakable(true)
        }
        item.setData(
            DataComponentTypes.CUSTOM_MODEL_DATA,
            CustomModelData.customModelData().addString(MODEL_KEY).build(),
        )
        return EnchantEffect.makeEnchantable(item)
    }

    fun isForgedNetherStarItem(item: ItemStack): Boolean {
        if (item.type != Material.NETHER_STAR) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun registerRecipe(plugin: JavaPlugin) {
        val key = NamespacedKey(plugin, "forged_nether_star")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape(
            " N ",
            "NNN",
            " N "
        )
        recipe.setIngredient('N', Material.NETHER_STAR)
        plugin.server.addRecipe(recipe)
    }

    fun activateShockwave(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()
        val corrupted = Essence.isCorrupted(player.inventory.itemInMainHand)

        val cdSeconds = if (corrupted) 13 else 15
        val cdMs = cdSeconds * 1000L
        val expiry = cooldowns[uuid]
        if (expiry != null && now < expiry) {
            val rem = (expiry - now) / 1000 + 1
            player.sendActionBar(
                Component.text("§8§l[파동] §f아직 쿨타임입니다! ${rem}초")
            )
            return false
        }
        cooldowns[uuid] = now + cdMs

        val baseDamage = if (corrupted) 12 else 2
        val pushPower = if (corrupted) 3.5 else 3.0

        val world = player.world
        val playerLoc = player.location.clone()
        val origin = playerLoc.toVector()
        val groundLoc = playerLoc.clone()
        groundLoc.y = groundLoc.y - 0.1

        val ringColor = if (corrupted) Color.fromRGB(0xAA00AA) else Color.fromRGB(0x555555)
        val ringParticle = if (corrupted) Particle.SOUL_FIRE_FLAME else Particle.ELECTRIC_SPARK

        world.spawnParticle(Particle.EXPLOSION, groundLoc, 3, 0.0, 0.0, 0.0, 0.0)
        world.spawnParticle(Particle.SWEEP_ATTACK, groundLoc, 40, 3.0, 0.1, 3.0, 0.2)
        world.playSound(playerLoc, Sound.ENTITY_ENDER_DRAGON_GROWL, 3.0f, 1.0f)

        val affectedEntities = world.getNearbyEntities(playerLoc, 12.0, 4.0, 12.0)
            .filter { it != player && it is LivingEntity }
            .map { it as LivingEntity }

        for (entity in affectedEntities) {
            val dir = entity.location.toVector().subtract(origin).also { it.y = 0.0 }
            val dist = dir.length()
            if (dist < 0.1) continue
            val force = (pushPower * (1.0 - dist / 14.0)).coerceAtLeast(0.5)
            entity.velocity = entity.velocity.add(dir.normalize().multiply(force)).also { it.y = 0.5 }
            if (corrupted) {
                EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, baseDamage.toDouble())
            }
        }

        val ringTask = object : BukkitRunnable() {
            var tick = 0
            val maxTicks = 14
            override fun run() {
                if (tick > maxTicks) {
                    this.cancel()
                    return
                }
                val radius = tick * 0.9 + 0.3
                val points = (radius * 6).toInt().coerceIn(8, 50)
                for (i in 0 until points) {
                    val angle = 2.0 * Math.PI * i / points
                    val x = radius * cos(angle)
                    val z = radius * sin(angle)
                    val loc = groundLoc.clone().add(x, 0.0, z)
                    world.spawnParticle(ringParticle, loc, 1, 0.0, 0.0, 0.0, 0.0)
                    world.spawnParticle(
                        Particle.DUST, loc, 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(ringColor, 1.5f), true
                    )
                }
                if (tick % 3 == 0 && radius < 11.0) {
                    world.playSound(playerLoc, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f + tick * 0.03f)
                }
                tick++
            }
        }.runTaskTimer(plugin, 0L, 2L)

        val initialRemaining = cdSeconds
        val taskKey = "forged_nether_star:$uuid"
        cooldownTasks[taskKey]?.cancel()
        val cdTask = object : BukkitRunnable() {
            var remaining = initialRemaining
            override fun run() {
                if (remaining <= 0) {
                    player.sendActionBar(
                        Component.text("✔ ", NamedTextColor.GREEN)
                            .append(Component.text("파동"))
                            .append(Component.text(" | 사용 가능!", NamedTextColor.GREEN))
                    )
                    this.cancel()
                    cooldownTasks.remove(taskKey)
                    return
                }
                player.sendActionBar(
                    Component.text("파동")
                        .append(Component.text(" | 쿨타임 ", NamedTextColor.GRAY))
                        .append(Component.text("%.1f초".format(remaining.toDouble()), NamedTextColor.YELLOW))
                )
                remaining--
            }
        }.runTaskTimer(plugin, 0L, 20L)
        cooldownTasks[taskKey] = cdTask

        return true
    }

    fun cleanup(player: Player) {
        val uuid = player.uniqueId
        cooldowns.remove(uuid)
        cooldownTasks.remove("forged_nether_star:$uuid")?.cancel()
    }
}
