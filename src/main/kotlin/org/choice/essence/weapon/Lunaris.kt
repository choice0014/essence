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
import org.bukkit.attribute.Attribute
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

object Lunaris {
    const val MODEL_KEY = "lunaris"
    private val cooldowns = ConcurrentHashMap<UUID, Long>()
    private val dualCooldowns = ConcurrentHashMap<UUID, Long>()
    private val slashCooldowns = ConcurrentHashMap<UUID, Long>()
    private val guardCooldowns = ConcurrentHashMap<UUID, Long>()
    private val cooldownTasks = ConcurrentHashMap<String, BukkitTask>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.STONE_SWORD)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&b&l루나리스"))
            meta.lore(
                listOf(
                    Essence.legacy("&7달의 힘이 깃든 전설의 검"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l스킬"),
                    Essence.legacy(" &f- &b좌클릭 &7달빛 검기"),
                    Essence.legacy(" &7  전방 나선형 범위 &e8블록"),
                    Essence.legacy(" &7  데미지 x1.75 &7쿨타임 &e0.5초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &b쉬프트+좌클릭 &7달빛 참"),
                    Essence.legacy(" &7  전방 180도 범위 &e6블록"),
                    Essence.legacy(" &7  데미지 x1.75 &7쿨타임 &e3초"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l쌍검"),
                    Essence.legacy(" &f- &d우클릭 &7문 버스트"),
                    Essence.legacy(" &7  원형 광역 범위 &e7블록"),
                    Essence.legacy(" &7  데미지 x1.75 &7쿨타임 &e2초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &d쉬프트+우클릭 &7달빛 수호"),
                    Essence.legacy(" &7  흡수 &bIII&f + 저항 &bI"),
                    Essence.legacy(" &7  지속 &e8초 &7쿨타임 &e15초"),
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

    fun isLunarisItem(item: ItemStack): Boolean {
        if (item.type != Material.STONE_SWORD) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun isHoldingLunaris(player: Player): Boolean {
        return isLunarisItem(player.inventory.itemInMainHand) ||
               isLunarisItem(player.inventory.itemInOffHand)
    }

    fun isDualWielding(player: Player): Boolean {
        return isLunarisItem(player.inventory.itemInMainHand) &&
               isLunarisItem(player.inventory.itemInOffHand)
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
        val corrupted = Essence.isCorrupted(player.inventory.itemInMainHand)
        val extraCd = if (corrupted) 500L else 0L

        val cooldownMs = (plugin.config.getDouble("weapons.lunaris.cooldown", 0.5) * 1000).toLong() + extraCd
        val expiry = cooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "검기", (expiry - now) / 1000.0, cooldowns)
            return false
        }
        cooldowns[uuid] = now + cooldownMs

        val range = plugin.config.getDouble("weapons.lunaris.range", 8.0)
        val damageAmt = computeDamage(player, plugin)

        val startLoc = player.eyeLocation
        val forward = startLoc.direction.normalize()

        // Perpendicular vectors for spiral rotation
        val upBase = Vector(0, 1, 0)
        val rightRaw = forward.clone().crossProduct(upBase)
        val right = if (rightRaw.lengthSquared() < 0.001) Vector(1, 0, 0) else rightRaw.normalize()
        val perpUp = right.clone().crossProduct(forward).normalize()

        val color = Color.fromRGB(150, 200, 255)
        val rangeSq = range * range
        val steps = 40
        val baseRadius = 0.3
        val maxRadius = 1.5
        val rotations = 3.0

        // Spiral particles
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            val dist = t * range
            val radius = baseRadius + t * (maxRadius - baseRadius)
            val angle = t * rotations * 2 * Math.PI
            val offset = right.clone().multiply(radius * cos(angle))
                .add(perpUp.clone().multiply(radius * sin(angle)))
            val pos = startLoc.clone().add(forward.clone().multiply(dist)).add(offset)
            player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(color, 1.5f), true)
            player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.05, 0.05, 0.05, 0.0)
        }

        val defaultDeg = 2 * atan(maxRadius / range) * 180 / Math.PI
        val coneAngle = plugin.config.getDouble("weapons.lunaris.cone_angle", defaultDeg) * Math.PI / 180.0
        if (player.uniqueId in Essence.hitboxPlayers) {
            val indicatorDust = Particle.DustOptions(Color.fromRGB(255, 200, 0), 0.6f)
            val outerRadius = range * Math.tan(coneAngle / 2)
            for (p in 0 until 12) {
                val a = 2 * Math.PI * p / 12
                val offset = right.clone().multiply(outerRadius * cos(a))
                    .add(perpUp.clone().multiply(outerRadius * sin(a)))
                val pos = startLoc.clone().add(forward.clone().multiply(range)).add(offset)
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, indicatorDust, true)
            }
        }

        val minDist = plugin.config.getDouble("weapons.lunaris.min_range", 1.5)
        val minDistSq = minDist * minDist
        val entities = player.world.getNearbyEntities(startLoc, range, range, range)
        for (entity in entities) {
            if (entity == player || entity !is LivingEntity) continue
            val entityCenter = entity.location.add(0.0, entity.height / 2, 0.0).toVector()
            val toEntity = entityCenter.subtract(startLoc.toVector())
            val distSq = toEntity.lengthSquared()
            if (distSq < minDistSq || distSq > rangeSq) continue
            if (forward.angle(toEntity.clone().normalize()) > coneAngle) continue

            EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damageAmt)
            val hitLoc = entity.location.add(0.0, 1.0, 0.0)
            player.world.spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 20, 0.3, 0.3, 0.3, 0.3)
            player.world.spawnParticle(Particle.END_ROD, hitLoc, 10, 0.3, 0.3, 0.3, 0.1)
        }

        player.playSound(player.location, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.5f, 1.3f)
        startCooldownDisplay(player, "검기", plugin.config.getDouble("weapons.lunaris.cooldown", 0.5) + (if (corrupted) 0.5 else 0.0), cooldowns)
        return true
    }

    fun activateDual(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()
        val corrupted = Essence.isCorrupted(player.inventory.itemInMainHand)
        val extraCd = if (corrupted) 500L else 0L

        val cooldownMs = (plugin.config.getDouble("weapons.lunaris.dual_cooldown", 2.0) * 1000).toLong() + extraCd
        val expiry = dualCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "문버스트", (expiry - now) / 1000.0, dualCooldowns)
            return false
        }
        dualCooldowns[uuid] = now + cooldownMs

        val range = plugin.config.getDouble("weapons.lunaris.dual_range", 7.0)
        val damageAmt = computeDamage(player, plugin)

        val loc = player.location.add(0.0, 0.5, 0.0)
        val color = Color.fromRGB(200, 180, 255)
        val rangeSq = range * range
        val rings = 20
        val particlesPerRing = 30

        for (ring in 1..rings) {
            val radius = ring * range / rings
            for (p in 0..particlesPerRing) {
                val angle = 2 * Math.PI * p / particlesPerRing
                val dx = radius * cos(angle)
                val dz = radius * sin(angle)
                val pos = loc.clone().add(dx, 0.0, dz)
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(color, 1.5f), true)
                player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.05, 0.05, 0.05, 0.0)
            }
        }

        val entities = player.getNearbyEntities(range, range, range)
        for (entity in entities) {
            if (entity == player || entity !is LivingEntity) continue
            val distSq = entity.location.distanceSquared(player.location)
            if (distSq < 0.25 || distSq > rangeSq) continue
            EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damageAmt)
            val hitLoc = entity.location.add(0.0, 1.0, 0.0)
            player.world.spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 20, 0.3, 0.3, 0.3, 0.3)
            player.world.spawnParticle(Particle.END_ROD, hitLoc, 10, 0.3, 0.3, 0.3, 0.1)
        }

        player.playSound(player.location, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.8f, 0.9f)
        startCooldownDisplay(player, "문버스트", plugin.config.getDouble("weapons.lunaris.dual_cooldown", 2.0) + (if (corrupted) 0.5 else 0.0), dualCooldowns)
        return true
    }

    fun activateMoonSlash(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()
        val corrupted = Essence.isCorrupted(player.inventory.itemInMainHand)
        val extraCd = if (corrupted) 500L else 0L

        val cooldownMs = (plugin.config.getDouble("weapons.lunaris.slash_cooldown", 3.0) * 1000).toLong() + extraCd
        val expiry = slashCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "달빛 참", (expiry - now) / 1000.0, slashCooldowns)
            return false
        }
        slashCooldowns[uuid] = now + cooldownMs

        val range = plugin.config.getDouble("weapons.lunaris.slash_range", 6.0)
        val damageAmt = computeDamage(player, plugin)

        val startLoc = player.eyeLocation
        val forward = startLoc.direction.normalize()
        val up = Vector(0, 1, 0)
        val rightRaw = forward.clone().crossProduct(up)
        val right = if (rightRaw.lengthSquared() < 0.001) Vector(1, 0, 0) else rightRaw.normalize()

        val color = Color.fromRGB(220, 180, 255)
        val rangeSq = range * range
        val rays = 14
        val particlesPerRay = 12

        // Fan-shaped particle arc (180°)
        for (r in 0 until rays) {
            val angle = (r.toDouble() / (rays - 1) - 0.5) * Math.PI
            val dir = forward.clone().multiply(cos(angle))
                .add(right.clone().multiply(sin(angle)))
                .normalize()
            for (p in 0..particlesPerRay) {
                val t = p.toDouble() / particlesPerRay
                val pos = startLoc.clone().add(dir.clone().multiply(t * range))
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(color, 1.5f), true)
                player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.05, 0.05, 0.05, 0.0)
            }
        }

        if (player.uniqueId in Essence.hitboxPlayers) {
            val fanDust = Particle.DustOptions(Color.fromRGB(255, 200, 0), 1.5f)
            for (p in 0..24) {
                val a = (p.toDouble() / 24 - 0.5) * Math.PI
                val dir = forward.clone().multiply(cos(a)).add(right.clone().multiply(sin(a))).normalize()
                val pos = startLoc.clone().add(dir.clone().multiply(range))
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, fanDust, true)
                player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
            for (edgeAngle in listOf(-Math.PI / 2, Math.PI / 2)) {
                val dir = forward.clone().multiply(cos(edgeAngle)).add(right.clone().multiply(sin(edgeAngle))).normalize()
                for (d in 0..range.toInt()) {
                    val pos = startLoc.clone().add(dir.clone().multiply(d.toDouble()))
                    player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, fanDust, true)
                }
            }
        }

        // Damage in 180° frontal cone
        val entities = player.world.getNearbyEntities(startLoc, range, range, range)
        for (entity in entities) {
            if (entity == player || entity !is LivingEntity) continue
            val entityCenter = entity.location.add(0.0, entity.height / 2, 0.0).toVector()
            val toEntity = entityCenter.subtract(startLoc.toVector())
            val distSq = toEntity.lengthSquared()
            if (distSq < 0.25 || distSq > rangeSq) continue
            if (forward.angle(toEntity.clone().normalize()) > Math.PI / 2) continue
            EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damageAmt)
            val hitLoc = entity.location.add(0.0, 1.0, 0.0)
            player.world.spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 25, 0.4, 0.4, 0.4, 0.3)
            player.world.spawnParticle(Particle.END_ROD, hitLoc, 15, 0.4, 0.4, 0.4, 0.1)
        }

        player.playSound(player.location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 0.5f)
        startCooldownDisplay(player, "달빛 참", plugin.config.getDouble("weapons.lunaris.slash_cooldown", 3.0) + (if (corrupted) 0.5 else 0.0), slashCooldowns)
        return true
    }

    fun activateMoonGuard(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()
        val corrupted = Essence.isCorrupted(player.inventory.itemInMainHand)
        val extraCd = if (corrupted) 500L else 0L

        val cooldownMs = (plugin.config.getDouble("weapons.lunaris.guard_cooldown", 15.0) * 1000).toLong() + extraCd
        val expiry = guardCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "달빛 수호", (expiry - now) / 1000.0, guardCooldowns)
            return false
        }
        guardCooldowns[uuid] = now + cooldownMs

        val durationSeconds = plugin.config.getInt("weapons.lunaris.guard_duration", 8)
        player.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, durationSeconds * 20, 2))
        player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, durationSeconds * 20, if (corrupted) 2 else 0))

        val loc = player.location.add(0.0, 1.0, 0.0)
        val color = Color.fromRGB(200, 230, 255)
        for (i in 0..36) {
            val angle = 2 * Math.PI * i / 36
            val x = 1.5 * cos(angle)
            val z = 1.5 * sin(angle)
            val pos = loc.clone().add(x, 0.0, z)
            player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(color, 1.5f), true)
            player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.05, 0.05, 0.05, 0.0)
        }

        player.playSound(player.location, Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.6f)
        startCooldownDisplay(player, "달빛 수호", plugin.config.getDouble("weapons.lunaris.guard_cooldown", 15.0) + (if (corrupted) 0.5 else 0.0), guardCooldowns)
        return true
    }

    private fun computeDamage(player: Player, plugin: Essence): Double {
        val corrupted = Essence.isCorrupted(player.inventory.itemInMainHand)
        val multiplier = if (corrupted) 2.0 else plugin.config.getDouble("weapons.lunaris.damage_multiplier", 1.75)
        val baseAttack = player.getAttribute(Attribute.ATTACK_DAMAGE)?.value ?: 5.0
        var damage = baseAttack * multiplier
        val strength = player.getPotionEffect(PotionEffectType.STRENGTH)
        if (strength != null) {
            damage += 3.0 * (strength.amplifier + 1)
        }
        return damage
    }

    fun cleanup(player: Player) {
        val id = player.uniqueId.toString()
        cooldownTasks.entries.removeIf { it.key.startsWith(id) }
        cooldowns.remove(player.uniqueId)
        dualCooldowns.remove(player.uniqueId)
        slashCooldowns.remove(player.uniqueId)
        guardCooldowns.remove(player.uniqueId)
    }
}