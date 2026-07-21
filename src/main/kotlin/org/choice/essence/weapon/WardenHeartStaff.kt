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
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import org.choice.essence.Essence
import kotlin.math.cos
import kotlin.math.sin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object WardenHeartStaff {
    const val MODEL_KEY = "warden_heart_staff"
private val beamCooldowns = ConcurrentHashMap<UUID, Long>()
private val burstCooldowns = ConcurrentHashMap<UUID, Long>()
private val blessCooldowns = ConcurrentHashMap<UUID, Long>()
    private val cooldownTasks = ConcurrentHashMap<String, BukkitTask>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.PAPER)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&5&l워든의 심장 스태프"))
            meta.lore(
                listOf(
                    Essence.legacy("&7워든의 힘이 깃든 강력한 스태프"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l능력"),
                    Essence.legacy(" &f- &c좌클릭 &7소닉 버스트"),
                    Essence.legacy(" &7  주변 폭발 충격파 &e5블록"),
                    Essence.legacy(" &7  데미지 &e15 &7넉백 &6강&7, 쿨타임 &e8초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &d우클릭 &7워든의 빔"),
                    Essence.legacy(" &7  전방에 강력한 충격파 발사"),
                    Essence.legacy(" &7  데미지 &e35 &7사거리 &e25m"),
                    Essence.legacy(" &7  쿨타임 &e6초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &d쉬프트+우클릭 &7워든의 가호"),
                    Essence.legacy(" &7  신속 III, 흡수 III, 힘 II 등 7종 버프"),
                    Essence.legacy(" &7  지속 &e10초 &7쿨타임 &e25초"),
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

    fun isStaffItem(item: ItemStack): Boolean {
        if (item.type != Material.PAPER) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun isHoldingStaff(player: Player): Boolean {
        return isStaffItem(player.inventory.itemInMainHand) ||
               isStaffItem(player.inventory.itemInOffHand)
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

    // === Beam (우클릭) ===

    fun activateBeam(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()

        val cooldownMs = (plugin.config.getDouble("weapons.warden_heart_staff.beam_cooldown", 6.0) * 1000).toLong()
        val expiry = beamCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "워든 빔", (expiry - now) / 1000.0, beamCooldowns)
            return false
        }
        beamCooldowns[uuid] = now + cooldownMs

        val range = plugin.config.getDouble("weapons.warden_heart_staff.range", 25.0)
        val damage = plugin.config.getDouble("weapons.warden_heart_staff.beam_damage", 35.0)
        val rangeSq = range * range

        val startLoc = player.eyeLocation
        val direction = startLoc.direction.normalize()

        player.world.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.5f, 0.6f)
        player.world.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_CHARGE, 2.0f, 0.8f)
        player.world.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 1.5f)

        // Charging particles at player
        for (i in 0..24) {
            val angle = 2 * Math.PI * i / 24
            val r = 1.5
            val pos = startLoc.clone().add(r * Math.cos(angle), 0.5, r * Math.sin(angle))
            player.world.spawnParticle(Particle.SONIC_BOOM, pos, 2, 0.0, 0.0, 0.0, 0.0)
            player.world.spawnParticle(Particle.ELECTRIC_SPARK, pos, 3, 0.15, 0.15, 0.15, 0.05)
            player.world.spawnParticle(Particle.SCULK_SOUL, pos, 1, 0.0, 0.0, 0.0, 0.0)
        }

        val hitEntities = mutableSetOf<UUID>()
        val coreColor = Color.fromRGB(0, 180, 255)
        val beamColor = Color.fromRGB(50, 220, 255)

        // Perpendicular axes for circular beam
        val upVec = Vector(0, 1, 0)
        val beamRightRaw = direction.clone().crossProduct(upVec)
        val beamRight = if (beamRightRaw.lengthSquared() < 0.001) Vector(1, 0, 0) else beamRightRaw.normalize()
        val beamUp = beamRight.clone().crossProduct(direction).normalize()

        object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                tick++
                if (tick > 25) {
                    cancel()
                    return
                }

                val beamDist = kotlin.math.min(range, tick * 2.5)

                // Beam particles - circular cross-section
                val beamRadius = 1.5 + kotlin.math.sin(tick * 0.5) * 0.3
                for (d in 0..beamDist.toInt() step 1) {
                    val base = startLoc.clone().add(direction.clone().multiply(d.toDouble()))
                    for (ring in 0..7) {
                        val rAngle = 2 * Math.PI * ring / 8 + tick * 0.3
                        val xOff = beamRadius * Math.cos(rAngle)
                        val yOff = beamRadius * Math.sin(rAngle)
                        val pos = base.clone().add(beamRight.clone().multiply(xOff)).add(beamUp.clone().multiply(yOff))
                        player.world.spawnParticle(Particle.SONIC_BOOM, pos, 1, 0.0, 0.0, 0.0, 0.0)
                        player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(beamColor, 1.5f), true)
                    }
                    // Core beam
                    val corePos = base.clone()
                    player.world.spawnParticle(Particle.DUST, corePos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(coreColor, 1.5f), true)
                    player.world.spawnParticle(Particle.ELECTRIC_SPARK, corePos, 1, 0.0, 0.0, 0.0, 0.0)
                }

                // End point burst
                val endPos = startLoc.clone().add(direction.clone().multiply(beamDist))
                player.world.spawnParticle(Particle.SONIC_BOOM, endPos, 10, 0.8, 0.8, 0.8, 0.0)
                player.world.spawnParticle(Particle.ELECTRIC_SPARK, endPos, 15, 0.8, 0.8, 0.8, 0.3)
                player.world.spawnParticle(Particle.SCULK_SOUL, endPos, 5, 0.5, 0.5, 0.5, 0.0)
                player.world.spawnParticle(Particle.EXPLOSION, endPos, 1, 0.0, 0.0, 0.0, 0.0)

                // Visualize hit detection zone (first 10 ticks)
                if (tick <= 10 && player.uniqueId in Essence.hitboxPlayers) {
                    val dust = Particle.DustOptions(Color.fromRGB(100, 220, 255), 2.0f)
                    for (d in 2..range.toInt() step 2) {
                        val center = startLoc.clone().add(direction.clone().multiply(d.toDouble()))
                        for (ring in 0..7) {
                            val a = 2 * Math.PI * ring / 8
                            val r = 2.0
                            val pos = center.clone().add(beamRight.clone().multiply(r * cos(a))).add(beamUp.clone().multiply(r * sin(a)))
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
                        if (entityCenter.distanceSquared(closest) > 4.0) continue

                        EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damage)
                        hitEntities.add(entity.uniqueId)

                        val hitLoc = entity.location.add(0.0, 1.0, 0.0)
                        player.world.spawnParticle(Particle.SONIC_BOOM, hitLoc, 40, 1.0, 1.0, 1.0, 0.0)
                        player.world.spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 50, 1.0, 1.0, 1.0, 0.5)
                        player.world.spawnParticle(Particle.SCULK_SOUL, hitLoc, 10, 0.5, 0.5, 0.5, 0.0)
                        player.world.spawnParticle(Particle.EXPLOSION, hitLoc, 2, 0.5, 0.5, 0.5, 0.0)
                        player.world.playSound(hitLoc, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.4f)
                        player.world.playSound(hitLoc, Sound.ENTITY_WARDEN_HURT, 1.0f, 0.5f)
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L)

        startCooldownDisplay(player, "워든 빔", plugin.config.getDouble("weapons.warden_heart_staff.beam_cooldown", 6.0), beamCooldowns)
        return true
    }

    // === Sonic Burst (좌클릭) ===

    fun activateSonicBurst(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()

        val cooldownMs = (plugin.config.getDouble("weapons.warden_heart_staff.burst_cooldown", 8.0) * 1000).toLong()
        val expiry = burstCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "소닉 버스트", (expiry - now) / 1000.0, burstCooldowns)
            return false
        }
        burstCooldowns[uuid] = now + cooldownMs

        val radius = plugin.config.getDouble("weapons.warden_heart_staff.burst_radius", 5.0)
        val damage = plugin.config.getDouble("weapons.warden_heart_staff.burst_damage", 15.0)
        val radiusSq = radius * radius

        val loc = player.location.add(0.0, 1.0, 0.0)

        player.world.playSound(loc, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.0f, 0.5f)
        player.world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 0.7f)

        // Expanding ring particles
        val burstColor = Color.fromRGB(80, 180, 255)
        for (ring in 0..12) {
            val r = ring * radius / 12
            for (p in 0..24) {
                val angle = 2 * Math.PI * p / 24
                val pos = loc.clone().add(r * Math.cos(angle), 0.0, r * Math.sin(angle))
                player.world.spawnParticle(Particle.SONIC_BOOM, pos, 1, 0.0, 0.0, 0.0, 0.0)
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(burstColor, 1.5f), true)
                player.world.spawnParticle(Particle.SCULK_SOUL, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // Hitbox indicator — radius circle on ground
        if (player.uniqueId in Essence.hitboxPlayers) {
            val indicatorDust = Particle.DustOptions(Color.fromRGB(80, 180, 255), 1.5f)
            for (p in 0..23) {
                val angle = 2 * Math.PI * p / 24
                val pos = loc.clone().add(radius * Math.cos(angle), 0.1, radius * Math.sin(angle))
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, indicatorDust, true)
                player.world.spawnParticle(Particle.GLOW, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // Damage + knockback nearby entities
        val entities = player.getNearbyEntities(radius, radius, radius)
        for (entity in entities) {
            if (entity == player || entity !is LivingEntity) continue
            val distSq = entity.location.distanceSquared(player.location)
            if (distSq > radiusSq || distSq < 0.25) continue

            EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damage)
            val kbVec = entity.location.toVector().subtract(player.location.toVector()).normalize().multiply(2.0 + EnchantEffect.knockbackBonus(player.inventory.itemInMainHand))
            kbVec.y = 0.5
            entity.velocity = entity.velocity.add(kbVec)

            val hitLoc = entity.location.add(0.0, 1.0, 0.0)
            player.world.spawnParticle(Particle.SONIC_BOOM, hitLoc, 25, 0.6, 0.6, 0.6, 0.0)
            player.world.spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 30, 0.6, 0.6, 0.6, 0.3)
            player.world.spawnParticle(Particle.SCULK_SOUL, hitLoc, 8, 0.3, 0.3, 0.3, 0.0)
            player.world.playSound(hitLoc, Sound.ENTITY_WARDEN_HURT, 1.0f, 0.5f)
        }

        startCooldownDisplay(player, "소닉 버스트", plugin.config.getDouble("weapons.warden_heart_staff.burst_cooldown", 8.0), burstCooldowns)
        return true
    }

    // === Blessing (쉬프트+우클릭) ===

    fun activateBlessing(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()

        val cooldownMs = (plugin.config.getDouble("weapons.warden_heart_staff.bless_cooldown", 25.0) * 1000).toLong()
        val expiry = blessCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "워든의 가호", (expiry - now) / 1000.0, blessCooldowns)
            return false
        }
        blessCooldowns[uuid] = now + cooldownMs

        val duration = plugin.config.getInt("weapons.warden_heart_staff.bless_duration", 10)
        val durationTicks = duration * 20

        val effects = listOf(
            PotionEffect(PotionEffectType.DARKNESS, durationTicks, 0),
            PotionEffect(PotionEffectType.SPEED, durationTicks, 2),
            PotionEffect(PotionEffectType.RESISTANCE, durationTicks, 0),
            PotionEffect(PotionEffectType.ABSORPTION, durationTicks, 2),
            PotionEffect(PotionEffectType.SATURATION, durationTicks, 1),
            PotionEffect(PotionEffectType.JUMP_BOOST, durationTicks, 1),
            PotionEffect(PotionEffectType.STRENGTH, durationTicks, 1),
        )

        effects.forEach { player.addPotionEffect(it) }

        // Visual
        val loc = player.location.add(0.0, 1.0, 0.0)
        val color = Color.fromRGB(80, 200, 255)
        for (i in 0..36) {
            val angle = 2 * Math.PI * i / 36
            val r = 2.0
            val pos = loc.clone().add(r * Math.cos(angle), 0.0, r * Math.sin(angle))
            player.world.spawnParticle(Particle.SONIC_BOOM, pos, 1, 0.0, 0.0, 0.0, 0.0)
            player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(color, 1.5f), true)
        }
        for (i in 0..20) {
            val angle = 2 * Math.PI * i / 20
            val r = 1.0
            val y = 2.0 + Math.sin(angle * 3) * 0.5
            val pos = loc.clone().add(r * Math.cos(angle), y, r * Math.sin(angle))
            player.world.spawnParticle(Particle.ELECTRIC_SPARK, pos, 2, 0.1, 0.1, 0.1, 0.0)
            player.world.spawnParticle(Particle.SCULK_SOUL, pos, 1, 0.0, 0.0, 0.0, 0.0)
        }

        player.world.playSound(player.location, Sound.ENTITY_WARDEN_EMERGE, 1.5f, 1.2f)
        player.world.playSound(player.location, Sound.BLOCK_BEACON_ACTIVATE, 1.0f, 1.5f)
        player.playSound(player.location, Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f, 1.2f)

        startCooldownDisplay(player, "워든의 가호", plugin.config.getDouble("weapons.warden_heart_staff.bless_cooldown", 25.0), blessCooldowns)
        return true
    }

    fun cleanup(player: Player) {
        val id = player.uniqueId.toString()
        cooldownTasks.entries.removeIf { it.key.startsWith(id) }
        beamCooldowns.remove(player.uniqueId)
        burstCooldowns.remove(player.uniqueId)
        blessCooldowns.remove(player.uniqueId)
    }
}
