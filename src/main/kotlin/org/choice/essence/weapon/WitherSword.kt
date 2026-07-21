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
import org.bukkit.entity.Fireball
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import kotlin.math.cos
import kotlin.math.sin
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

object WitherSword {
    const val MODEL_KEY = "wither_sword"

    private val skullCds = ConcurrentHashMap<UUID, Long>()
    private val sliceCds = ConcurrentHashMap<UUID, Long>()
    private val rushCds = ConcurrentHashMap<UUID, Long>()
    private val furyCds = ConcurrentHashMap<UUID, Long>()
    private val cdTasks = ConcurrentHashMap<String, BukkitTask>()
    private val damageGuard = ConcurrentHashMap<UUID, UUID>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.NETHERITE_SWORD)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&8&l위더의 검"))
            meta.lore(
                listOf(
                    Essence.legacy("&7위더의 어둠이 깃든 돌검"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l스킬"),
                    Essence.legacy(" &f- &c좌클릭 &7영혼 베기"),
                    Essence.legacy(" &7  180도 전방 베기"),
                    Essence.legacy(" &7  데미지 &e9 &7| 반경 &e5m &7| 쿨 &e0.8초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &c우클릭 &7위더 스컬"),
                    Essence.legacy(" &7  위더 해골 발사"),
                    Essence.legacy(" &7  데미지 &e12 &7| 쿨 &e3초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &5쉬프트+좌클릭 &7어둠의 돌진"),
                    Essence.legacy(" &7  전방 돌진 + 경로 피해"),
                    Essence.legacy(" &7  데미지 &e10 &7| 거리 &e6m &7| 쿨 &e6초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &5쉬프트+우클릭 &7위더의 분노"),
                    Essence.legacy(" &7  힘 II + 저항 II + 속도 I &e8초"),
                    Essence.legacy(" &7  주변 지속 피해 &7| 쿨 &e17.5초"),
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

    fun isSwordItem(item: ItemStack): Boolean {
        if (item.type != Material.NETHERITE_SWORD) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun createRecipe(plugin: Essence): ShapedRecipe {
        val key = NamespacedKey(plugin, "wither_sword")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape("WWW", "SIS", "NNN")
        recipe.setIngredient('W', Material.WITHER_SKELETON_SKULL)
        recipe.setIngredient('S', Material.SOUL_SAND)
        recipe.setIngredient('I', Material.NETHERITE_SWORD)
        recipe.setIngredient('N', Material.NETHERITE_INGOT)
        return recipe
    }

    private fun startCd(player: Player, name: String, seconds: Double, map: ConcurrentHashMap<UUID, Long>) {
        val key = "${player.uniqueId}:$name"
        cdTasks[key]?.cancel()
        val task = object : BukkitRunnable() {
            override fun run() {
                val exp = map[player.uniqueId] ?: run { cancel(); return }
                val rem = (exp - System.currentTimeMillis()) / 1000.0
                if (rem <= 0) {
                    player.sendActionBar(
                        Component.text("✔ ", NamedTextColor.GREEN)
                            .append(Component.text(name))
                            .append(Component.text(" | 사용 가능!", NamedTextColor.GREEN))
                    )
                    cancel(); return
                }
                player.sendActionBar(
                    Component.text(name)
                        .append(Component.text(" | 쿨타임 ", NamedTextColor.GRAY))
                        .append(Component.text("%.1f초".format(rem), NamedTextColor.YELLOW))
                )
            }
        }.runTaskTimer(Essence.instance, 0L, 2L)
        cdTasks[key] = task
    }

    private fun checkCd(player: Player, name: String, map: ConcurrentHashMap<UUID, Long>): Boolean {
        val now = System.currentTimeMillis()
        val exp = map[player.uniqueId]
        if (exp != null && now < exp) {
            startCd(player, name, (exp - now) / 1000.0, map)
            return false
        }
        return true
    }

    private fun setCd(player: Player, seconds: Double, map: ConcurrentHashMap<UUID, Long>) {
        map[player.uniqueId] = System.currentTimeMillis() + (seconds * 1000).toLong()
    }

    private fun dealDamage(entity: LivingEntity, damage: Double, player: Player) {
        damageGuard[entity.uniqueId] = player.uniqueId
        EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damage)
    }

    fun isGuardedDamage(entityUuid: UUID, playerUuid: UUID): Boolean {
        val guard = damageGuard[entityUuid]
        if (guard != null && guard == playerUuid) {
            damageGuard.remove(entityUuid)
            return true
        }
        return false
    }

    private val skullColor = Color.fromRGB(60, 40, 0)
    private val darkColor = Color.fromRGB(30, 0, 50)
    private val furyColor = Color.fromRGB(80, 0, 120)

    // ════════════════════════════════════════════
    //  SKILL 1 — 좌클릭: 위더 스컬
    // ════════════════════════════════════════════

    fun activateSkull(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "위더 스컬", skullCds)) return false
        val cd = plugin.config.getDouble("weapons.wither_sword.skull_cooldown", 3.0)
        setCd(player, cd, skullCds)

        val damage = plugin.config.getDouble("weapons.wither_sword.skull_damage", 12.0)
        val speed = plugin.config.getDouble("weapons.wither_sword.skull_speed", 1.8)
        val w = player.world

        val skull = player.launchProjectile(Fireball::class.java)
        skull.velocity = player.location.direction.normalize().multiply(speed)
        skull.setYield(0f)
        skull.setIsIncendiary(false)
        skull.isGlowing = true

        w.playSound(player.location, Sound.ENTITY_WITHER_SHOOT, 1.0f, 1.0f)
        w.playSound(player.location, Sound.ENTITY_WITHER_AMBIENT, 0.6f, 0.7f)

        val dust = Particle.DustOptions(skullColor, 1.5f)
        val trailTask = object : BukkitRunnable() {
            override fun run() {
                if (!skull.isValid) { cancel(); return }
                val loc = skull.location
                w.spawnParticle(Particle.DUST, loc, 2, 0.1, 0.1, 0.1, 0.0, dust, true)
                w.spawnParticle(Particle.SMOKE, loc, 1, 0.1, 0.1, 0.1, 0.0)
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, loc, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }.runTaskTimer(plugin, 1L, 1L)

        object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                tick++
                if (!skull.isValid || tick > 60) {
                    trailTask.cancel()
                    cancel()
                    return
                }
                val hit = skull.getNearbyEntities(1.2, 1.2, 1.2).firstOrNull { e ->
                    e is LivingEntity && e.uniqueId != player.uniqueId
                }
                if (hit is LivingEntity) {
                    dealDamage(hit, damage, player)
                    hit.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 60, 0))
                    val hl = hit.eyeLocation
                    w.spawnParticle(Particle.DUST, hl, 15, 0.5, 0.5, 0.5, 0.0, Particle.DustOptions(skullColor, 2.0f), true)
                    w.spawnParticle(Particle.SMOKE, hl, 10, 0.5, 0.5, 0.5, 0.1)
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, hl, 5, 0.2, 0.2, 0.2, 0.0)
                    w.playSound(hl, Sound.ENTITY_WITHER_HURT, 1.0f, 0.8f)
                    skull.remove()
                    trailTask.cancel()
                    cancel()
                }
            }
        }.runTaskTimer(plugin, 1L, 1L)

        startCd(player, "위더 스컬", cd, skullCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 2 — 좌클릭: 영혼 베기 (180도 참격)
    // ════════════════════════════════════════════

    fun activateSoulSlice(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "영혼 베기", sliceCds)) return false
        val cd = plugin.config.getDouble("weapons.wither_sword.soul_slice_cooldown", 0.8)
        setCd(player, cd, sliceCds)

        val range = plugin.config.getDouble("weapons.wither_sword.soul_slice_range", 5.0)
        val damage = plugin.config.getDouble("weapons.wither_sword.soul_slice_damage", 9.0)
        val w = player.world
        val startLoc = player.eyeLocation
        val dir = startLoc.direction.normalize()

        w.playSound(player.location, Sound.ENTITY_WITHER_SKELETON_STEP, 1.5f, 0.6f)
        w.playSound(player.location, Sound.ENTITY_WITHER_AMBIENT, 1.0f, 1.2f)

        // Hitbox indicator — 180° semi-circle boundary
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(80, 0, 120), 1.5f)
            val right = dir.clone().crossProduct(Vector(0, 1, 0)).normalize()
            for (a in 0..32) {
                val angle = -Math.PI / 2 + Math.PI * a / 32
                val pos = startLoc.clone()
                    .add(dir.clone().multiply(cos(angle) * range))
                    .add(right.clone().multiply(sin(angle) * range))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        val dust = Particle.DustOptions(darkColor, 2.0f)
        val right = dir.clone().crossProduct(Vector(0, 1, 0)).normalize()
        for (t in 0..10) {
            val progress = t / 10.0
            val rad = range * progress
            for (a in 0..16) {
                val angle = -Math.PI / 2 + Math.PI * a / 16
                val pos = startLoc.clone()
                    .add(dir.clone().multiply(cos(angle) * rad))
                    .add(right.clone().multiply(sin(angle) * rad))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                w.spawnParticle(Particle.SWEEP_ATTACK, pos, 1, 0.0, 0.0, 0.0, 0.0)
                w.spawnParticle(Particle.SOUL, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        val hitEntities = mutableSetOf<UUID>()
        for (e in w.getNearbyEntities(startLoc, range, range, range)) {
            if (e == player || e !is LivingEntity || e.uniqueId in hitEntities) continue
            val to = e.location.add(0.0, e.height / 2, 0.0).toVector().subtract(startLoc.toVector())
            val dsq = to.lengthSquared()
            if (dsq > range * range || dsq < 0.25) continue
            if (dir.angle(to) > Math.PI / 2) continue
            hitEntities.add(e.uniqueId)
            dealDamage(e as LivingEntity, damage, player)
            e.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 80, 0))
            e.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 60, 0))
            val hl = e.location.add(0.0, 1.0, 0.0)
            w.spawnParticle(Particle.DUST, hl, 20, 0.5, 0.5, 0.5, 0.0, Particle.DustOptions(darkColor, 2.5f), true)
            w.spawnParticle(Particle.SOUL, hl, 10, 0.3, 0.3, 0.3, 0.0)
            w.spawnParticle(Particle.SMOKE, hl, 8, 0.3, 0.3, 0.3, 0.05)
        }

        startCd(player, "영혼 베기", cd, sliceCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 3 — 쉬프트+좌클릭: 어둠의 돌진
    // ════════════════════════════════════════════

    fun activateDarkRush(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "어둠의 돌진", rushCds)) return false
        val cd = plugin.config.getDouble("weapons.wither_sword.dark_rush_cooldown", 6.0)
        setCd(player, cd, rushCds)

        val range = plugin.config.getDouble("weapons.wither_sword.dark_rush_range", 6.0)
        val damage = plugin.config.getDouble("weapons.wither_sword.dark_rush_damage", 10.0)
        val w = player.world

        w.playSound(player.location, Sound.ENTITY_WITHER_SHOOT, 1.5f, 0.5f)
        w.playSound(player.location, Sound.ENTITY_WITHER_SKELETON_AMBIENT, 1.0f, 0.8f)

        val dir = player.location.direction.normalize()
        dir.y = 0.0
        if (dir.lengthSquared() < 0.01) return false
        dir.normalize()
        player.velocity = dir.clone().multiply(range * 0.5)
        player.velocity = player.velocity.setY(0.3)

        val startLoc = player.location.clone()
        val dust = Particle.DustOptions(darkColor, 2.0f)
        val hitEntities = mutableSetOf<UUID>()

        object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                tick++
                if (tick > 20) { cancel(); return }
                val current = player.location
                for (e in current.getNearbyEntities(2.0, 2.0, 2.0)) {
                    if (e == player || e !is LivingEntity || e.uniqueId in hitEntities) continue
                    dealDamage(e as LivingEntity, damage, player)
                    hitEntities.add(e.uniqueId)
                    e.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 40, 0))
                    val hl = e.eyeLocation
                    w.spawnParticle(Particle.DUST, hl, 10, 0.4, 0.4, 0.4, 0.0, Particle.DustOptions(skullColor, 2.0f), true)
                    w.spawnParticle(Particle.SOUL, hl, 5, 0.2, 0.2, 0.2, 0.0)
                }
                val trail = current.add(0.0, 0.5, 0.0)
                w.spawnParticle(Particle.DUST, trail, 5, 0.3, 0.3, 0.3, 0.0, dust, true)
                w.spawnParticle(Particle.SMOKE, trail, 3, 0.2, 0.2, 0.2, 0.02)
                w.spawnParticle(Particle.SOUL, trail, 2, 0.1, 0.1, 0.1, 0.0)
            }
        }.runTaskTimer(plugin, 0L, 1L)

        startCd(player, "어둠의 돌진", cd, rushCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 4 — 쉬프트+우클릭: 위더의 분노
    // ════════════════════════════════════════════

    fun activateFury(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "위더의 분노", furyCds)) return false
        val cd = plugin.config.getDouble("weapons.wither_sword.fury_cooldown", 17.5)
        setCd(player, cd, furyCds)

        val duration = plugin.config.getInt("weapons.wither_sword.fury_duration", 8)
        val dt = duration * 20
        val auraRadius = plugin.config.getDouble("weapons.wither_sword.fury_aura_radius", 5.0)
        val auraDamage = plugin.config.getDouble("weapons.wither_sword.fury_aura_damage", 3.0)
        val w = player.world

        player.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, dt, 1))
        player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, dt, 1))
        player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, dt, 0))

        w.playSound(player.location, Sound.ENTITY_WITHER_SPAWN, 1.5f, 1.0f)
        w.playSound(player.location, Sound.ENTITY_WITHER_AMBIENT, 1.0f, 0.3f)

        // Hitbox indicator — aura radius circle
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(120, 0, 160), 1.5f)
            val loc = player.location.add(0.0, 0.1, 0.0)
            for (p in 0..31) {
                val a = 2 * Math.PI * p / 32
                val pos = loc.clone().add(auraRadius * cos(a), 0.0, auraRadius * sin(a))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // Initial burst
        val loc = player.location.add(0.0, 1.0, 0.0)
        val dust = Particle.DustOptions(furyColor, 2.5f)
        for (i in 0..35) {
            val a = 2 * Math.PI * i / 36
            val pos = loc.clone().add(3.0 * cos(a), 0.0, 3.0 * sin(a))
            w.spawnParticle(Particle.DUST, pos, 2, 0.0, 0.0, 0.0, 0.0, dust, true)
            w.spawnParticle(Particle.SOUL, pos, 2, 0.0, 0.0, 0.0, 0.0)
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, pos, 1, 0.0, 0.0, 0.0, 0.0)
        }

        // Periodic aura damage + particles
        object : BukkitRunnable() {
            var t = 0
            override fun run() {
                t++
                if (t > duration) { cancel(); return }
                val center = player.location.add(0.0, 1.0, 0.0)
                for (i in 0..23) {
                    val a = 2 * Math.PI * i / 24 + t * 0.2
                    val pos = center.clone().add(auraRadius * cos(a), 0.0, auraRadius * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                    w.spawnParticle(Particle.SOUL, pos, 1, 0.0, 0.0, 0.0, 0.0)
                }
                for (e in player.getNearbyEntities(auraRadius, auraRadius, auraRadius)) {
                    if (e !is LivingEntity || e == player) continue
                    dealDamage(e, auraDamage, player)
                    e.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 40, 0))
                    val hl = e.eyeLocation
                    w.spawnParticle(Particle.DUST, hl, 8, 0.3, 0.3, 0.3, 0.0, Particle.DustOptions(furyColor, 2.0f), true)
                    w.spawnParticle(Particle.SOUL, hl, 4, 0.2, 0.2, 0.2, 0.0)
                }
            }
        }.runTaskTimer(plugin, 0L, 20L)

        // Rising pillar particles
        object : BukkitRunnable() {
            var t = 0
            override fun run() {
                t++
                if (t > 16) { cancel(); return }
                val base = player.location.add(0.0, 0.5 + t * 0.3, 0.0)
                w.spawnParticle(Particle.DUST, base, 3, 0.2, 0.2, 0.2, 0.0, dust, true)
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, base, 2, 0.1, 0.1, 0.1, 0.0)
            }
        }.runTaskTimer(plugin, 0L, 2L)

        startCd(player, "위더의 분노", cd, furyCds)
        return true
    }

    fun cleanup(player: Player) {
        skullCds.remove(player.uniqueId)
        sliceCds.remove(player.uniqueId)
        rushCds.remove(player.uniqueId)
        furyCds.remove(player.uniqueId)
        cdTasks.entries.removeIf { it.key.startsWith(player.uniqueId.toString()) }
    }
}
