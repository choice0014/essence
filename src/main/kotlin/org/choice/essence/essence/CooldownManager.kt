package org.choice.essence.essence

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object CooldownManager {
    private val cooldowns = ConcurrentHashMap<UUID, MutableMap<EssenceType, Long>>()
    private val tasks = ConcurrentHashMap<UUID, MutableMap<EssenceType, BukkitTask>>()
    private val noFallDamage = ConcurrentHashMap.newKeySet<UUID>()

    fun isOnCooldown(player: Player, type: EssenceType): Boolean {
        val now = System.currentTimeMillis()
        val map = cooldowns[player.uniqueId] ?: return false
        val expiry = map[type] ?: return false
        if (now >= expiry) {
            map.remove(type)
            return false
        }
        return true
    }

    fun remaining(player: Player, type: EssenceType): Int {
        val now = System.currentTimeMillis()
        val map = cooldowns[player.uniqueId] ?: return 0
        val expiry = map[type] ?: return 0
        if (now >= expiry) {
            map.remove(type)
            return 0
        }
        return ((expiry - now) / 1000 + 1).toInt()
    }

    fun startCooldown(player: Player, type: EssenceType, seconds: Int) {
        val uuid = player.uniqueId
        val expiry = System.currentTimeMillis() + seconds * 1000L
        cooldowns.computeIfAbsent(uuid) { mutableMapOf() }[type] = expiry

        if (type == EssenceType.RED || type == EssenceType.RED_CORRUPTED) {
            noFallDamage.add(uuid)
        }

        val skillName = type.skill.name
        val task = object : BukkitRunnable() {
            var remaining = seconds
            override fun run() {
                if (remaining <= 0) {
                    player.sendActionBar(
                        Component.text("✔ ", NamedTextColor.GREEN)
                            .append(Component.text(skillName))
                            .append(Component.text(" | 사용 가능!", NamedTextColor.GREEN))
                    )
                    this.cancel()
                    tasks[uuid]?.remove(type)
                    return
                }
                player.sendActionBar(
                    Component.text(skillName)
                        .append(Component.text(" | 쿨타임 ", NamedTextColor.GRAY))
                        .append(Component.text("${remaining}초", NamedTextColor.YELLOW))
                )
                remaining--
            }
        }.runTaskTimer(Essence.instance, 0L, 20L)

        tasks.computeIfAbsent(uuid) { mutableMapOf() }[type] = task
    }

    fun setNoFallDamage(player: Player) {
        noFallDamage.add(player.uniqueId)
    }

    fun consumeNoFallDamage(player: Player): Boolean {
        return noFallDamage.remove(player.uniqueId)
    }

    fun cleanup(player: Player) {
        val uuid = player.uniqueId
        tasks[uuid]?.values?.forEach { it.cancel() }
        tasks.remove(uuid)
        cooldowns.remove(uuid)
        noFallDamage.remove(uuid)
    }
}
