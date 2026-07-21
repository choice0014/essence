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
import kotlin.math.cos
import kotlin.math.sin

object EndOfDoom {
    const val MODEL_KEY = "end_of_doom"
    private val cooldowns = ConcurrentHashMap<UUID, Long>()
    private val cooldownTasks = ConcurrentHashMap<String, BukkitTask>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.PAPER)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&5&l엔드의 멸망"))
            meta.lore(
                listOf(
                    Essence.legacy("&7엔더 드래곤의 힘이 깃든 최종 병기"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l능력"),
                    Essence.legacy(" &f- &d우클릭 &7드래곤 브레스 빔"),
                    Essence.legacy(" &7  전방으로 드래곤 브레스 빔 직사"),
                    Essence.legacy(" &7  &d데미지 &e24 &r&7| &d사거리 &e25m"),
                    Essence.legacy(" &7  &d쿨타임 &e8초"),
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

    fun isDoomItem(item: ItemStack): Boolean {
        if (item.type != Material.PAPER) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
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

        val cooldownMs = ((if (corrupted) 6.0 else plugin.config.getDouble("weapons.end_of_doom.cooldown", 8.0)) * 1000).toLong()
        val expiry = cooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "드래곤 브레스", (expiry - now) / 1000.0, cooldowns)
            return false
        }
        cooldowns[uuid] = now + cooldownMs

        val range = if (corrupted) 30.0 else plugin.config.getDouble("weapons.end_of_doom.range", 25.0)
        val damage = if (corrupted) 30.0 else plugin.config.getDouble("weapons.end_of_doom.damage", 24.0)

        val startLoc = player.eyeLocation
        val direction = startLoc.direction.normalize()
        val world = player.world
        val dustPurple = Particle.DustOptions(Color.fromRGB(180, 60, 255), 1.5f)
        val dustWhite = Particle.DustOptions(Color.WHITE, 1.0f)

        world.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.0f, 0.7f)
        world.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_SHOOT, 2.0f, 1.2f)

        val hitEntities = mutableSetOf<UUID>()

        object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                tick++
                if (tick > 25) {
                    cancel()
                    return
                }
                val beamDist = kotlin.math.min(range, tick * 2.0)

                for (d in 0..beamDist.toInt() step 1) {
                    val base = startLoc.clone().add(direction.clone().multiply(d.toDouble()))
                    for (ring in 0..3) {
                        val a = 2 * Math.PI * ring / 4 + tick * 0.3
                        val r = 0.5
                        val pos = base.clone().add(r * cos(a), r * sin(a), 0.0)
                        world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dustPurple, true)
                        world.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
                    }
                }

                val endPos = startLoc.clone().add(direction.clone().multiply(beamDist))
                world.spawnParticle(Particle.DUST, endPos, 20, 0.6, 0.6, 0.6, 0.0, dustPurple, true)
                world.spawnParticle(Particle.GLOW, endPos, 10, 0.5, 0.5, 0.5, 0.0)
                world.spawnParticle(Particle.ELECTRIC_SPARK, endPos, 8, 0.5, 0.5, 0.5, 0.1)

                // Hitbox indicator — hit radius cylinder
                if (player.uniqueId in Essence.hitboxPlayers && tick <= 10) {
                    val hitboxDust = Particle.DustOptions(Color.fromRGB(180, 60, 255), 1.5f)
                    for (d in 2..range.toInt() step 2) {
                        val center = startLoc.clone().add(direction.clone().multiply(d.toDouble()))
                        for (ring in 0..5) {
                            val a = 2 * Math.PI * ring / 6
                            val pos = center.clone().add(1.2 * cos(a), 1.2 * sin(a), 0.0)
                            world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hitboxDust, true)
                            world.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
                        }
                    }
                }

                if (tick % 2 == 0) {
                    val entities = world.getNearbyEntities(startLoc, range, range, range)
                    for (entity in entities) {
                        if (entity == player || entity !is LivingEntity || entity.uniqueId in hitEntities) continue
                        val center = entity.location.add(0.0, entity.height / 2, 0.0).toVector()
                        val toEntity = center.clone().subtract(startLoc.toVector())
                        val t = toEntity.dot(direction)
                        if (t < 0 || t > beamDist) continue
                        val closest = startLoc.toVector().add(direction.clone().multiply(t))
                        if (center.distanceSquared(closest) > 1.44) continue
                        EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damage)
                        hitEntities.add(entity.uniqueId)
                        val hitLoc = entity.location.add(0.0, 1.0, 0.0)
                        world.spawnParticle(Particle.DUST, hitLoc, 40, 0.8, 0.8, 0.8, 0.0, dustPurple, true)
                        world.spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 20, 0.5, 0.5, 0.5, 0.3)
                        world.spawnParticle(Particle.EXPLOSION, hitLoc, 1, 0.0, 0.0, 0.0, 0.0)
                        world.playSound(hitLoc, Sound.ENTITY_ENDER_DRAGON_HURT, 1.0f, 0.8f)
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L)

        startCooldownDisplay(player, "드래곤 브레스", if (corrupted) 6.0 else plugin.config.getDouble("weapons.end_of_doom.cooldown", 8.0), cooldowns)
        return true
    }

    fun cleanup(player: Player) {
        val id = player.uniqueId.toString()
        cooldownTasks.entries.removeIf { it.key.startsWith(id) }
        cooldowns.remove(player.uniqueId)
    }
}
