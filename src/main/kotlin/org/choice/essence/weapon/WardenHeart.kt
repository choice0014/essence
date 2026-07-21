package org.choice.essence.weapon

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object WardenHeart {
    const val MODEL_KEY = "warden_heart"
    private val cooldowns = ConcurrentHashMap<UUID, Long>()
    private val cooldownTasks = ConcurrentHashMap<String, BukkitTask>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.PAPER)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&5&l워든의 심장"))
            meta.lore(
                listOf(
                    Essence.legacy("&7워든의 힘이 깃든 강력한 심장"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l능력"),
                    Essence.legacy(" &f- &d우클릭 &7워든의 빔"),
                    Essence.legacy(" &7  전방에 워든의 충격파 발사"),
                    Essence.legacy(" &7  데미지 &e20 &7사거리 &e20m"),
                    Essence.legacy(" &7  쿨타임 &e6초"),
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

    fun isWardenHeartItem(item: ItemStack): Boolean {
        if (item.type != Material.PAPER) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun isHoldingWardenHeart(player: Player): Boolean {
        return isWardenHeartItem(player.inventory.itemInMainHand) ||
               isWardenHeartItem(player.inventory.itemInOffHand)
    }

    private fun taskKey(player: Player, name: String) = "${player.uniqueId}:$name"

    private fun startCooldownDisplay(player: Player, skillName: String, cooldownSeconds: Double, map: ConcurrentHashMap<UUID, Long>) {
        val key = taskKey(player, skillName)
        cooldownTasks[key]?.cancel()
        val task = object : BukkitRunnable() {
            override fun run() {
                val expiry = map[player.uniqueId] ?: run { cancel(); return }
                val remaining = (expiry - System.currentTimeMillis()) / 1000.0
                if (remaining <= 0) {
                    player.sendActionBar(
                        Component.text("✔ ", NamedTextColor.GREEN)
                            .append(Component.text(skillName))
                            .append(Component.text(" | 사용 가능!", NamedTextColor.GREEN))
                    )
                    cancel()
                    return
                }
                player.sendActionBar(
                    Component.text(skillName)
                        .append(Component.text(" | 쿨타임 ", NamedTextColor.GRAY))
                        .append(Component.text("%.1f초".format(remaining), NamedTextColor.YELLOW))
                )
            }
        }.runTaskTimer(Essence.instance, 0L, 2L)
        cooldownTasks[key] = task
    }

    fun activate(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()
        val item = player.inventory.itemInMainHand
        val corrupted = Essence.isCorrupted(item)

        val cooldownMs = ((if (corrupted) 5.0 else plugin.config.getDouble("weapons.warden_heart.cooldown", 6.0)) * 1000).toLong()
        val expiry = cooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "워든 빔", (expiry - now) / 1000.0, cooldowns)
            return false
        }
        cooldowns[uuid] = now + cooldownMs

        val range = if (corrupted) 25.0 else plugin.config.getDouble("weapons.warden_heart.range", 20.0)
        val damage = if (corrupted) 25.0 else plugin.config.getDouble("weapons.warden_heart.damage", 20.0)
        val rangeSq = range * range

        val startLoc = player.eyeLocation
        val direction = startLoc.direction.normalize()

        player.world.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.0f, 0.8f)
        player.world.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_CHARGE, 1.5f, 1.0f)

        // Charging particles at player
        for (i in 0..16) {
            val angle = 2 * Math.PI * i / 16
            val dx = 1.2 * Math.cos(angle)
            val dz = 1.2 * Math.sin(angle)
            val pos = startLoc.clone().add(dx, 0.5, dz)
            player.world.spawnParticle(Particle.SONIC_BOOM, pos, 1, 0.0, 0.0, 0.0, 0.0)
            player.world.spawnParticle(Particle.ELECTRIC_SPARK, pos, 2, 0.1, 0.1, 0.1, 0.05)
        }

        val hitEntities = mutableSetOf<UUID>()
        val coreColor = Color.fromRGB(0, 200, 255)

        object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                tick++
                if (tick > 20) {
                    cancel()
                    return
                }

                val beamDist = kotlin.math.min(range, tick * 2.0)

                // Beam particles - 3 parallel lines for thickness
                for (d in 0..beamDist.toInt() step 1) {
                    val base = startLoc.clone().add(direction.clone().multiply(d.toDouble()))
                    for (ring in 0..2) {
                        val rAngle = 2 * Math.PI * ring / 3 + tick * 0.5
                        val offset = 0.4
                        val xOff = offset * Math.cos(rAngle)
                        val yOff = offset * Math.sin(rAngle)
                        val pos = base.clone().add(xOff, yOff, 0.0)
                        player.world.spawnParticle(Particle.SONIC_BOOM, pos, 1, 0.0, 0.0, 0.0, 0.0)
                        player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(coreColor, 1.5f), true)
                    }
                }

                // End point burst
                val endPos = startLoc.clone().add(direction.clone().multiply(beamDist))
                player.world.spawnParticle(Particle.SONIC_BOOM, endPos, 5, 0.5, 0.5, 0.5, 0.0)
                player.world.spawnParticle(Particle.ELECTRIC_SPARK, endPos, 8, 0.5, 0.5, 0.5, 0.2)

                // Visualize hit detection zone (first 10 ticks)
                if (tick <= 10 && player.uniqueId in Essence.hitboxPlayers) {
                    val dust = Particle.DustOptions(Color.fromRGB(0, 255, 255), 2.0f)
                    for (d in 2..range.toInt() step 2) {
                        val center = startLoc.clone().add(direction.clone().multiply(d.toDouble()))
                        for (ring in 0..5) {
                            val a = 2 * Math.PI * ring / 6
                            val r = 1.2
                            val pos = center.clone().add(r * Math.cos(a), r * Math.sin(a), 0.0)
                            player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                            player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
                        }
                    }
                }

                if (tick % 2 == 0) {
                    val entities = player.world.getNearbyEntities(startLoc, range, range, range)
                    for (entity in entities) {
                        if (entity == player || entity !is LivingEntity || entity.uniqueId in hitEntities) continue
                        val entityCenter = entity.location.add(0.0, entity.height / 2, 0.0).toVector()
                        val toEntity = entityCenter.clone().subtract(startLoc.toVector())
                        val t = toEntity.dot(direction)
                        if (t < 0 || t > beamDist) continue
                        val closest = startLoc.toVector().add(direction.clone().multiply(t))
                        if (entityCenter.distanceSquared(closest) > 1.44) continue

                        EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damage)
                        hitEntities.add(entity.uniqueId)

                        val hitLoc = entity.location.add(0.0, 1.0, 0.0)
                        player.world.spawnParticle(Particle.SONIC_BOOM, hitLoc, 30, 0.8, 0.8, 0.8, 0.0)
                        player.world.spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 40, 0.8, 0.8, 0.8, 0.5)
                        player.world.spawnParticle(Particle.EXPLOSION, hitLoc, 1, 0.0, 0.0, 0.0, 0.0)
                        player.world.playSound(hitLoc, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.5f)
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L)

        startCooldownDisplay(player, "워든 빔", if (corrupted) 5.0 else plugin.config.getDouble("weapons.warden_heart.cooldown", 6.0), cooldowns)
        return true
    }

    fun cleanup(player: Player) {
        val id = player.uniqueId.toString()
        cooldownTasks.entries.removeIf { it.key.startsWith(id) }
        cooldowns.remove(player.uniqueId)
    }
}
