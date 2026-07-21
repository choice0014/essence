package org.choice.essence.weapon

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.LivingEntity
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

object Card {
    const val MODEL_KEY = "card"
    const val MAX_PROJECTILES = 10
    const val MAX_TICKS = 30
    private val singleCooldowns = ConcurrentHashMap<UUID, Long>()
    private val barrageCooldowns = ConcurrentHashMap<UUID, Long>()
    private val buffCooldowns = ConcurrentHashMap<UUID, Long>()
    private val cooldownTasks = ConcurrentHashMap<String, BukkitTask>()
    private val buffedPlayers = mutableSetOf<UUID>()
    private val trackedProjectiles = ConcurrentHashMap<Int, TrackedProjectile>()
    private val projectileCounts = ConcurrentHashMap<UUID, Int>()

    private data class TrackedProjectile(
        val entity: ItemDisplay,
        val task: BukkitTask,
        val damage: Double,
        val shooterId: UUID,
    )

    fun createItem(): ItemStack {
        val item = ItemStack(Material.PAPER)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&f&l카드"))
            meta.lore(
                listOf(
                    Essence.legacy("&7날카로운 마법 카드"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l스킬"),
                    Essence.legacy(" &f- &e좌클릭 &7카드 발사"),
                    Essence.legacy(" &7  단일 투사체 발사"),
                    Essence.legacy(" &7  쿨타임 &e0.3초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &e우클릭 &7카드 난사"),
                    Essence.legacy(" &7  5장의 카드 확산 발사"),
                    Essence.legacy(" &7  쿨타임 &e2초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &e쉬프트+좌클릭 &7가속"),
                    Essence.legacy(" &7  신속 II, 쿨타임 50% 감소"),
                    Essence.legacy(" &7  지속 &e8초, 쿨타임 &e12초"),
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

    fun isCardItem(item: ItemStack): Boolean {
        if (item.type != Material.PAPER) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun isHoldingCard(player: Player): Boolean {
        return isCardItem(player.inventory.itemInMainHand) ||
               isCardItem(player.inventory.itemInOffHand)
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

    // === Skill: Single Card Shot ===

    fun shootCard(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()
        val cd = plugin.config.getDouble("weapons.card.single_card_cooldown", 0.3)
        val cooldownMs = ((if (uuid in buffedPlayers) cd * 0.5 else cd) * 1000).toLong()
        val expiry = singleCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "카드 발사", (expiry - now) / 1000.0, singleCooldowns)
            return false
        }
        singleCooldowns[uuid] = now + cooldownMs

        val damage = plugin.config.getDouble("weapons.card.card_damage", 4.0)
        val snowball = spawnCardProjectile(player, plugin, player.location.direction.normalize().multiply(1.8), damage)

        player.playSound(player.location, Sound.ENTITY_ARROW_SHOOT, 0.5f, 1.5f)
        startCooldownDisplay(player, "카드 발사", cd, singleCooldowns)
        return true
    }

    // === Skill: Card Barrage ===

    fun shootBarrage(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()
        val corrupted = Essence.isCorrupted(player.inventory.itemInMainHand)
        val cd = if (corrupted) 4.0 else plugin.config.getDouble("weapons.card.barrage_cooldown", 2.0)
        val cooldownMs = ((if (uuid in buffedPlayers) cd * 0.5 else cd) * 1000).toLong()
        val expiry = barrageCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "카드 난사", (expiry - now) / 1000.0, barrageCooldowns)
            return false
        }
        barrageCooldowns[uuid] = now + cooldownMs

        val count = if (corrupted) 7 else plugin.config.getInt("weapons.card.barrage_count", 5)
        val damage = plugin.config.getDouble("weapons.card.card_damage", 4.0)
        val baseDir = player.location.direction.normalize()
        val up = Vector(0, 1, 0)
        val rightRaw = baseDir.clone().crossProduct(up)
        val right = if (rightRaw.lengthSquared() < 0.001) Vector(1, 0, 0) else rightRaw.normalize()
        val spreadAngle = 30.0 * Math.PI / 180.0

        // Hitbox indicator — spread arc
        if (player.uniqueId in Essence.hitboxPlayers) {
            val rayDist = 20.0
            val hitboxDust = Particle.DustOptions(Color.fromRGB(255, 200, 50), 1.2f)
            for (side in -1..1 step 2) {
                val spread = side * spreadAngle / 2
                val dir = baseDir.clone().multiply(Math.cos(spread)).add(right.clone().multiply(Math.sin(spread)))
                for (d in 0..rayDist.toInt() step 1) {
                    val pos = player.eyeLocation.clone().add(dir.clone().multiply(d.toDouble()))
                    player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hitboxDust, true)
                }
            }
            for (p in 0..11) {
                val a = Math.PI * p / 12 - spreadAngle / 2
                val dir = baseDir.clone().multiply(Math.cos(a)).add(right.clone().multiply(Math.sin(a)))
                val pos = player.eyeLocation.clone().add(dir.clone().multiply(20.0))
                player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        for (i in 0 until count) {
            val ratio = (i.toDouble() / (count - 1)) - 0.5
            val dir = baseDir.clone().multiply(cos(ratio * spreadAngle))
                .add(right.clone().multiply(sin(ratio * spreadAngle)))
                .normalize()
                .multiply(1.8)
            spawnCardProjectile(player, plugin, dir, damage)
        }

        player.playSound(player.location, Sound.ENTITY_BLAZE_SHOOT, 0.5f, 1.2f)
        startCooldownDisplay(player, "카드 난사", cd, barrageCooldowns)
        return true
    }

    // === Skill: Buff ===

    fun activateBuff(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()
        val corrupted = Essence.isCorrupted(player.inventory.itemInMainHand)

        val cd = plugin.config.getDouble("weapons.card.buff_cooldown", 12.0) * (if (corrupted) 0.25 else 1.0)
        val cooldownMs = (cd * 1000).toLong()
        val expiry = buffCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "가속", (expiry - now) / 1000.0, buffCooldowns)
            return false
        }
        buffCooldowns[uuid] = now + cooldownMs

        val duration = plugin.config.getInt("weapons.card.buff_duration", 8)
        player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration * 20, if (corrupted) 2 else 1))
        buffedPlayers.add(uuid)
        plugin.server.scheduler.runTaskLater(plugin, Runnable { buffedPlayers.remove(uuid) }, duration * 20L)

        val loc = player.location.add(0.0, 1.0, 0.0)
        val color = Color.fromRGB(255, 255, 200)
        for (i in 0..18) {
            val angle = 2 * Math.PI * i / 18
            val x = 1.5 * cos(angle)
            val z = 1.5 * sin(angle)
            val pos = loc.clone().add(x, 0.0, z)
            player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(color, 1.5f), true)
            player.world.spawnParticle(Particle.CRIT, pos, 1, 0.05, 0.05, 0.05, 0.0)
        }

        player.playSound(player.location, Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.6f)
        startCooldownDisplay(player, "가속", plugin.config.getDouble("weapons.card.buff_cooldown", 12.0), buffCooldowns)
        return true
    }

    // === Projectile helpers ===

    private fun spawnCardProjectile(player: Player, plugin: Essence, velocity: Vector, damage: Double): ItemDisplay? {
        val uuid = player.uniqueId
        val count = projectileCounts.getOrDefault(uuid, 0)
        if (count >= MAX_PROJECTILES) return null
        projectileCounts[uuid] = count + 1

        val loc = player.eyeLocation

        val display = player.world.spawn(loc, ItemDisplay::class.java)
        display.setItemStack(ItemStack(Material.PAPER).apply {
            setData(
                DataComponentTypes.CUSTOM_MODEL_DATA,
                CustomModelData.customModelData().addString(MODEL_KEY).build(),
            )
        })
        display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED)
        display.setTransformation(Transformation(
            Vector3f(),
            Quaternionf().rotateX(Math.toRadians(90.0).toFloat()),
            Vector3f(1f, 1f, 1f),
            Quaternionf(),
        ))
        display.setInterpolationDuration(1)
        display.setTeleportDuration(1)

        val color = Color.fromRGB(255, 255, 200)
        val speed = velocity.length()
        val dir = velocity.clone().normalize()
        val task = object : BukkitRunnable() {
            var tick = 0
            var pos = loc.clone()
            override fun run() {
                tick++
                if (tick > MAX_TICKS || !display.isValid) {
                    if (display.isValid) display.remove()
                    trackedProjectiles.remove(display.entityId)
                    projectileCounts[uuid] = (projectileCounts[uuid] ?: 1) - 1
                    cancel()
                    return
                }
                val stepVec = dir.clone().multiply(speed / 4.0)
                for (step in 0 until 4) {
                    pos.add(stepVec)
                    if (pos.block.type.isSolid) {
                        display.world.spawnParticle(Particle.ELECTRIC_SPARK, pos, 10, 0.3, 0.3, 0.3, 0.1)
                        display.remove()
                        trackedProjectiles.remove(display.entityId)
                        projectileCounts[uuid] = (projectileCounts[uuid] ?: 1) - 1
                        cancel()
                        return
                    }
                }
                display.teleport(pos)

                display.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(color, 1.5f), true)
                display.world.spawnParticle(Particle.CRIT, pos, 2, 0.05, 0.05, 0.05, 0.0)

                val hit = display.getNearbyEntities(0.6, 0.6, 0.6).firstOrNull { e ->
                    e is LivingEntity && e.uniqueId != uuid
                }
                if (hit is LivingEntity) {
                    EnchantEffect.damageWithEnchants(hit, player, player.inventory.itemInMainHand, damage)
                    val hitLoc = hit.location.add(0.0, 1.0, 0.0)
                    hit.world.spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 15, 0.3, 0.3, 0.3, 0.1)
                    hit.world.spawnParticle(Particle.CRIT, hitLoc, 10, 0.3, 0.3, 0.3, 0.1)
                    display.remove()
                    trackedProjectiles.remove(display.entityId)
                    projectileCounts[uuid] = (projectileCounts[uuid] ?: 1) - 1
                    cancel()
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        trackedProjectiles[display.entityId] = TrackedProjectile(display, task, damage, uuid)
        return display
    }

    fun isCardProjectile(entityId: Int): Boolean = trackedProjectiles.containsKey(entityId)

    fun getCardProjectileDamage(entityId: Int): Double {
        return trackedProjectiles[entityId]?.damage ?: 4.0
    }

    fun getCardProjectileShooter(entityId: Int): UUID? {
        return trackedProjectiles[entityId]?.shooterId
    }

    fun removeTrackedProjectile(entityId: Int) {
        trackedProjectiles[entityId]?.task?.cancel()
        trackedProjectiles.remove(entityId)
    }

    // === Cleanup ===

    fun cleanup(player: Player) {
        val uuid = player.uniqueId
        val id = uuid.toString()
        cooldownTasks.entries.removeIf { it.key.startsWith(id) }
        singleCooldowns.remove(uuid)
        barrageCooldowns.remove(uuid)
        buffCooldowns.remove(uuid)
        buffedPlayers.remove(uuid)
        projectileCounts.remove(uuid)
        trackedProjectiles.entries.removeIf { (_, tp) ->
            if (tp.shooterId == uuid) {
                tp.task.cancel()
                if (tp.entity.isValid) tp.entity.remove()
                true
            } else false
        }
    }
}
