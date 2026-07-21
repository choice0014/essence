package org.choice.essence.weapon

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.choice.essence.Essence
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

object EndOfDoomStaff {
    const val MODEL_KEY = "end_of_doom_staff"

    private val breathCds = ConcurrentHashMap<UUID, Long>()
    private val curseCds = ConcurrentHashMap<UUID, Long>()
    private val enhancedCds = ConcurrentHashMap<UUID, Long>()
    private val flightCds = ConcurrentHashMap<UUID, Long>()
    private val ultimateCds = ConcurrentHashMap<UUID, Long>()
    private val cdTasks = ConcurrentHashMap<String, BukkitTask>()
    private val damageGuard = ConcurrentHashMap<UUID, UUID>()
    private var ultimateAnimation: BukkitTask? = null
    val noFallPlayers = ConcurrentHashMap.newKeySet<UUID>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.PAPER)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&5&l엔더 드래곤의 지팡이"))
            meta.lore(
                listOf(
                    Essence.legacy("&7엔더 드래곤의 힘이 깃든 지팡이"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l스킬"),
                    Essence.legacy(" &f- &c좌클릭 &7드래곤 브레스"),
                    Essence.legacy(" &7  전방 빔 발사"),
                    Essence.legacy(" &7  데미지 &e12 &7| 사거리 &e15m &7| 쿨 &e1.5초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &c우클릭 &7저주"),
                    Essence.legacy(" &7  주변 적 위터 + 구속 II &e5초"),
                    Essence.legacy(" &7  반경 &e6m &7| 쿨 &e7.5초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &5쉬프트+좌클릭 &7강화 브레스"),
                    Essence.legacy(" &7  점프 후 강화 빔 발사"),
                    Essence.legacy(" &7  데미지 &e28 &7| 사거리 &e25m &7| 쿨 &e12.5초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &5쉬프트+우클릭 &7비행"),
                    Essence.legacy(" &7  &e5초 &7간 비행 가능"),
                    Essence.legacy(" &7  쿨 &e25초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &dF키 &7궁극기 - 멸망의 구체"),
                    Essence.legacy(" &7  2초 차징 후 거대 구체 발사"),
                    Essence.legacy(" &7  데미지 &e55 &7| 사거리 &e30m &7| 쿨 &e60초"),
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

    fun createRecipe(plugin: Essence): ShapedRecipe {
        val key = NamespacedKey(plugin, "end_of_doom_staff")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape("SBS", "BEB", "SBS")
        recipe.setIngredient('S', Material.SHULKER_SHELL)
        recipe.setIngredient('B', Material.BLAZE_ROD)
        recipe.setIngredient('E', RecipeChoice.ExactChoice(EndOfDoom.createItem()))
        return recipe
    }

    // ── Cooldown ──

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

    // ════════════════════════════════════════════
    //  Beam helper (shared by breath / enhanced)
    // ════════════════════════════════════════════

    private fun fireBeam(
        player: Player, plugin: Essence,
        range: Double, damage: Double,
        startLoc: Location, direction: org.bukkit.util.Vector,
        color: Color, speed: Double = 2.0,
        radius: Double = 0.7, maxTicks: Int = 25,
        isEnhanced: Boolean = false,
    ) {
        val w = player.world
        val dust = Particle.DustOptions(color, if (isEnhanced) 2.5f else 1.5f)
        val hitEntities = mutableSetOf<UUID>()

        w.playSound(startLoc, Sound.ENTITY_ENDER_DRAGON_SHOOT, 1.5f, if (isEnhanced) 0.6f else 0.9f)

        object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                tick++
                if (tick > maxTicks) { cancel(); return }
                val beamDist = kotlin.math.min(range, tick * speed)

                for (d in 0..beamDist.toInt() step 1) {
                    val base = startLoc.clone().add(direction.clone().multiply(d.toDouble()))
                    val ringCount = if (isEnhanced) 6 else 3
                    for (ring in 0 until ringCount) {
                        val a = 2 * Math.PI * ring / ringCount + tick * 0.3
                        val r = if (isEnhanced) 1.2 else 0.6
                        val pos = base.clone().add(r * cos(a), r * sin(a), 0.0)
                        w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                            Particle.DustOptions(if (isEnhanced) Color.fromRGB(200, 80, 255) else color, if (isEnhanced) 2.5f else 1.5f), true)
                        w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
                        if (isEnhanced) {
                            w.spawnParticle(Particle.ELECTRIC_SPARK, pos, 1, 0.1, 0.1, 0.1, 0.0)
                        }
                    }
                }

                if (tick % 2 == 0) {
                    val entities = w.getNearbyEntities(startLoc, range, range, range)
                    for (entity in entities) {
                        if (entity == player || entity !is LivingEntity || entity.uniqueId in hitEntities) continue
                        val center = entity.location.add(0.0, entity.height / 2, 0.0).toVector()
                        val toEntity = center.clone().subtract(startLoc.toVector())
                        val t = toEntity.dot(direction)
                        if (t < 0 || t > beamDist) continue
                        val closest = startLoc.toVector().add(direction.clone().multiply(t))
                        val hitR = if (isEnhanced) 2.0 else 1.2
                        if (center.distanceSquared(closest) > hitR * hitR) continue
                        dealDamage(entity, damage, player)
                        hitEntities.add(entity.uniqueId)
                        val hl = entity.location.add(0.0, 1.0, 0.0)
                        w.spawnParticle(Particle.DUST, hl, if (isEnhanced) 50 else 25, 0.6, 0.6, 0.6, 0.0,
                            Particle.DustOptions(Color.fromRGB(180, 60, 255), 2.5f), true)
                        w.spawnParticle(Particle.EXPLOSION, hl, 1, 0.0, 0.0, 0.0, 0.0)
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L)
    }

    // ════════════════════════════════════════════
    //  SKILL 1 — 좌클릭: 드래곤 브레스
    // ════════════════════════════════════════════

    fun activateBreath(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "드래곤 브레스", breathCds)) return false
        val cd = plugin.config.getDouble("weapons.end_of_doom_staff.breath_cooldown", 1.5)
        setCd(player, cd, breathCds)

        val range = plugin.config.getDouble("weapons.end_of_doom_staff.breath_range", 15.0)
        val damage = plugin.config.getDouble("weapons.end_of_doom_staff.breath_damage", 12.0)

        // Hitbox indicator — beam range
        if (player.uniqueId in Essence.hitboxPlayers) {
            val dir = player.eyeLocation.direction.normalize()
            val hbDust = Particle.DustOptions(Color.fromRGB(160, 50, 230), 1.5f)
            for (d in 0 until range.toInt() step 2) {
                val pos = player.eyeLocation.clone().add(dir.clone().multiply(d.toDouble()))
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        fireBeam(
            player, plugin, range, damage,
            player.eyeLocation, player.eyeLocation.direction.normalize(),
            Color.fromRGB(160, 50, 230),
            speed = 2.0, radius = 0.7, maxTicks = 20,
        )

        startCd(player, "드래곤 브레스", cd, breathCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 2 — 우클릭: 저주
    // ════════════════════════════════════════════

    fun activateCurse(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "저주", curseCds)) return false
        val cd = plugin.config.getDouble("weapons.end_of_doom_staff.curse_cooldown", 7.5)
        setCd(player, cd, curseCds)

        val radius = plugin.config.getDouble("weapons.end_of_doom_staff.curse_radius", 6.0)
        val durSec = 5
        val slownessAmp = plugin.config.getInt("weapons.end_of_doom_staff.curse_slowness_amplifier", 1)
        val w = player.world
        val darkPurple = Color.fromRGB(40, 5, 80)
        val brightPurple = Color.fromRGB(180, 60, 255)
        val center = player.location.add(0.0, 0.5, 0.0)

        w.playSound(player.location, Sound.ENTITY_WITHER_SPAWN, 2.0f, 0.4f)
        w.playSound(player.location, Sound.ENTITY_EVOKER_CAST_SPELL, 2.0f, 0.6f)

        // Hitbox indicator — curse radius ring
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(180, 60, 255), 1.5f)
            for (p in 0..31) {
                val a = 2 * Math.PI * p / 32
                val pos = center.clone().add(radius * cos(a), 0.0, radius * sin(a))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // Expanding wave — clean rings that grow outward from player
        object : BukkitRunnable() {
            var t = 0
            override fun run() {
                t++
                if (t > 12) { cancel(); return }
                val r = radius * t / 12
                for (layer in 0..1) {
                    val yOff = layer * 1.0
                    for (p in 0..23) {
                        val a = 2 * Math.PI * p / 24
                        val pos = center.clone().add(r * cos(a), yOff, r * sin(a))
                        w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                            Particle.DustOptions(darkPurple, 2.0f), true)
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        // Curse all entities in radius — glowing + wither + slowness II
        val cursed = HashSet<UUID>()
        for (e in w.getNearbyEntities(center, radius, radius, radius)) {
            if (e == player || e !is LivingEntity) continue
            val living = e as LivingEntity
            if (living.location.distanceSquared(center) > radius * radius) continue
            cursed.add(living.uniqueId)

            living.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, durSec * 20, 0))
            living.addPotionEffect(PotionEffect(PotionEffectType.WITHER, durSec * 20, 0))
            living.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, durSec * 20, slownessAmp))

            val hl = living.eyeLocation
            w.spawnParticle(Particle.DUST, hl, 40, 0.8, 0.8, 0.8, 0.0,
                Particle.DustOptions(darkPurple, 3.0f), true)
            w.spawnParticle(Particle.END_ROD, hl, 15, 0.4, 0.4, 0.4, 0.0)
            w.spawnParticle(Particle.EXPLOSION, hl, 1, 0.0, 0.0, 0.0, 0.0)
        }

        if (cursed.isNotEmpty()) {
            player.sendActionBar(Essence.legacy("&d&l[저주] &7${cursed.size}명에게 저주를 걸었습니다!"))
        }

        startCd(player, "저주", cd, curseCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 3 — 쉬프트+좌클릭: 강화 브레스
    // ════════════════════════════════════════════

    fun activateEnhancedBeam(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "강화 브레스", enhancedCds)) return false
        val cd = plugin.config.getDouble("weapons.end_of_doom_staff.enhanced_cooldown", 12.5)
        setCd(player, cd, enhancedCds)

        val range = plugin.config.getDouble("weapons.end_of_doom_staff.enhanced_range", 25.0)
        val damage = plugin.config.getDouble("weapons.end_of_doom_staff.enhanced_damage", 28.0)
        val jumpHeight = plugin.config.getDouble("weapons.end_of_doom_staff.enhanced_jump_height", 3.0)
        val w = player.world

        // Jump — fall damage immunity for 5s
        noFallPlayers.add(player.uniqueId)
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            noFallPlayers.remove(player.uniqueId)
        }, 100L)

        player.velocity = player.velocity.setY(Math.sqrt(jumpHeight * 0.42).coerceAtMost(2.0))
        w.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.5f, 0.7f)

        // Hitbox indicator — enhanced beam range
        if (player.uniqueId in Essence.hitboxPlayers) {
            val dir = player.eyeLocation.direction.normalize()
            val hbDust = Particle.DustOptions(Color.fromRGB(180, 60, 255), 1.5f)
            for (d in 0 until range.toInt() step 2) {
                val pos = player.eyeLocation.clone().add(dir.clone().multiply(d.toDouble()))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // Charge particles
        val chargeColor = Color.fromRGB(180, 60, 255)
        object : BukkitRunnable() {
            var ct = 0
            override fun run() {
                ct++
                if (ct > 6) { cancel(); return }
                val loc = player.location.add(0.0, 1.5, 0.0)
                for (i in 0..7) {
                    val a = 2 * Math.PI * i / 8 + ct * 0.5
                    val r = 0.5 + ct * 0.2
                    val pos = loc.clone().add(r * cos(a), 0.3 * sin(a * 3), r * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(chargeColor, 2.0f), true)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        // Fire beam after brief delay (at peak of jump)
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            fireBeam(
                player, plugin, range, damage,
                player.eyeLocation, player.eyeLocation.direction.normalize(),
                Color.fromRGB(200, 80, 255),
                speed = 2.5, radius = 1.2, maxTicks = 25,
                isEnhanced = true,
            )
        }, 8L)

        startCd(player, "강화 브레스", cd, enhancedCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 4 — 쉬프트+우클릭: 비행
    // ════════════════════════════════════════════

    private val flightActive = ConcurrentHashMap<UUID, Boolean>()

    fun activateFlight(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "비행", flightCds)) return false
        val cd = plugin.config.getDouble("weapons.end_of_doom_staff.flight_cooldown", 25.0)
        setCd(player, cd, flightCds)

        val duration = plugin.config.getInt("weapons.end_of_doom_staff.flight_duration", 5)
        val w = player.world

        player.setAllowFlight(true)
        player.setFlying(true)
        flightActive[player.uniqueId] = true

        w.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_FLAP, 2.0f, 1.2f)
        w.playSound(player.location, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.5f)

        // Flight particles
        object : BukkitRunnable() {
            var t = 0
            override fun run() {
                t++
                if (t > duration * 20 || !flightActive.getOrDefault(player.uniqueId, false)) {
                    cancel(); return
                }
                val loc = player.location.add(0.0, 0.3, 0.0)
                for (i in 0..3) {
                    val a = 2 * Math.PI * i / 4 + t * 0.2
                    val r = 1.0
                    val pos = loc.clone().add(r * cos(a), 0.0, r * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(Color.fromRGB(100, 30, 200), 1.5f), true)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        // End flight
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            if (flightActive.getOrDefault(player.uniqueId, false)) {
                player.setFlying(false)
                player.setAllowFlight(false)
                flightActive.remove(player.uniqueId)
                w.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8f, 0.7f)
            }
        }, (duration * 20).toLong())

        startCd(player, "비행", cd, flightCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 5 — F키: 궁극기 - 멸망의 구체
    // ════════════════════════════════════════════

    fun activateUltimate(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "멸망의 구체", ultimateCds)) return false
        val cd = plugin.config.getDouble("weapons.end_of_doom_staff.ultimate_cooldown", 60.0)
        setCd(player, cd, ultimateCds)

        val chargeTime = plugin.config.getDouble("weapons.end_of_doom_staff.ultimate_charge_time", 2.5)
        val range = plugin.config.getDouble("weapons.end_of_doom_staff.ultimate_range", 30.0)
        val damage = plugin.config.getDouble("weapons.end_of_doom_staff.ultimate_damage", 55.0)
        val maxScale = plugin.config.getDouble("weapons.end_of_doom_staff.ultimate_max_scale", 5.0)
        val w = player.world

        // Hitbox indicator — black hole acquisition range
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(60, 10, 100), 1.5f)
            val center = player.location.add(0.0, 0.1, 0.0)
            for (p in 0..47) {
                val a = 2 * Math.PI * p / 48
                val pos = center.clone().add(range * cos(a), 0.0, range * sin(a))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // Cancel any existing animation
        ultimateAnimation?.cancel()

        // Stun player during charge — fall damage immunity
        noFallPlayers.add(player.uniqueId)
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            noFallPlayers.remove(player.uniqueId)
        }, 100L)

        val originalWalkSpeed = player.walkSpeed
        player.setWalkSpeed(0.0f)

        w.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.0f, 0.4f)
        w.playSound(player.location, Sound.BLOCK_BEACON_ACTIVATE, 1.0f, 0.5f)

        val chargeLoc = player.location.clone()

        // Charge animation — rise up
        val chargeTask = object : BukkitRunnable() {
            var ct = 0
            override fun run() {
                ct++
                if (ct > chargeTime * 20) {
                    player.setWalkSpeed(originalWalkSpeed)
                    cancel()
                    // Spawn the ItemDisplay projectile
                    spawnOrb(player, plugin, chargeLoc, range, damage, maxScale, w)
                    return
                }
                val progress = ct.toDouble() / (chargeTime * 20)
                val rise = progress * 3.0

                // Slowly rise
                val up = player.location.clone().add(0.0, 0.08, 0.0)
                player.teleport(up)

                // Charging particles — vortex
                val center = player.location.add(0.0, 1.0, 0.0)
                for (i in 0..11) {
                    val a = 2 * Math.PI * i / 12 + ct * 0.3
                    val r = 1.5 + progress * 2.0
                    val y = Math.sin(a * 2 + ct * 0.5) * 0.5
                    val pos = center.clone().add(r * cos(a), y + progress * 1.0, r * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(Color.fromRGB(180, 60, 255), 2.0f), true)
                    w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
                }

                // Ground ring
                for (i in 0..23) {
                    val a = 2 * Math.PI * i / 24
                    val r = 2.0 + progress * 2.0
                    val pos = chargeLoc.clone().add(r * cos(a), 0.05, r * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(Color.fromRGB(100, 20, 180), 2.0f), true)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)
        ultimateAnimation = chargeTask

        return true
    }

    private fun spawnOrb(
        player: Player, plugin: Essence,
        origin: Location, maxRange: Double, damage: Double,
        maxScale: Double, w: org.bukkit.World,
    ) {
        val dir = player.eyeLocation.direction.normalize()
        val spawnLoc = player.eyeLocation.add(dir.clone().multiply(2.0))

        val display = w.spawn(spawnLoc, ItemDisplay::class.java)
        display.setItemStack(EndOfDoom.createItem())
        display.setInterpolationDuration(1)
        display.setBillboard(Display.Billboard.FIXED)
        val brightness = Display.Brightness(15, 15)
        display.setBrightness(brightness)

        w.playSound(spawnLoc, Sound.ENTITY_ENDER_DRAGON_SHOOT, 2.0f, 0.3f)
        w.playSound(spawnLoc, Sound.ENTITY_WITHER_SHOOT, 2.0f, 0.5f)
        w.playSound(spawnLoc, Sound.BLOCK_PORTAL_AMBIENT, 3.0f, 0.3f)

        val black = Color.fromRGB(10, 0, 20)
        val purple = Color.fromRGB(120, 30, 200)
        val brightPurple = Color.fromRGB(200, 80, 255)

        object : BukkitRunnable() {
            var t = 0
            val speed = 0.3
            val maxTicks = (maxRange / speed).toInt()
            val pos = spawnLoc.clone()
            val dotEnts = HashMap<UUID, Long>()
            var hasDealtInitialDamage = false

            override fun run() {
                t++
                if (t > maxTicks || t > 200) {
                    display.remove()
                    w.spawnParticle(Particle.EXPLOSION, pos, 10, 3.0, 3.0, 3.0, 0.0)
                    w.spawnParticle(Particle.FLASH, pos, 1, 0.0, 0.0, 0.0, 0.0)
                    w.playSound(pos, Sound.ENTITY_GENERIC_EXPLODE, 4.0f, 0.3f)
                    for (e in pos.getNearbyEntities(8.0, 8.0, 8.0)) {
                        if (e == player) continue
                        val dist = e.location.distance(pos)
                        if (dist > 8.0) continue
                        val knockDir = e.location.toVector().subtract(pos.toVector()).normalize().also { it.y = 0.5 }
                        val knockStrength = (1.0 - dist / 8.0).coerceIn(0.2, 1.0) * 2.0
                        e.velocity = e.velocity.add(knockDir.multiply(knockStrength))
                        if (e is LivingEntity) {
                            dealDamage(e, damage * 0.5, player)
                            e.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 100, 1))
                            e.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 60, 2))
                        }
                    }
                    cancel()
                    return
                }

                val scale = (1.5f + (t * 0.12f)).coerceAtMost(maxScale.toFloat())
                pos.add(dir.clone().multiply(speed))
                display.teleport(pos)

                val rotation = Quaternionf().rotateY(t * 0.3f)
                display.setTransformation(Transformation(
                    Vector3f(),
                    rotation,
                    Vector3f(scale, scale, scale),
                    Quaternionf(),
                ))

                val effectRadius = 1.5 + scale * 0.8

                val layers = 8
                val pointsPerLayer = 16
                for (layer in 0 until layers) {
                    val phi = Math.PI * layer / (layers - 1)
                    val yOff = effectRadius * 0.7 * cos(phi)
                    val ringR = effectRadius * 0.7 * sin(phi)
                    val spin = t * 0.08
                    for (p in 0 until pointsPerLayer) {
                        val theta = 2 * Math.PI * p / pointsPerLayer + spin * (1.0 + layer * 0.3)
                        val x = ringR * cos(theta)
                        val z = ringR * sin(theta)
                        val spherePos = pos.clone().add(x, yOff, z)
                        w.spawnParticle(Particle.DUST, spherePos, 2, 0.0, 0.0, 0.0, 0.0,
                            Particle.DustOptions(if (layer % 2 == 0) purple else brightPurple, 2.0f), true)
                        w.spawnParticle(Particle.END_ROD, spherePos, 1, 0.0, 0.0, 0.0, 0.0)
                    }
                }

                for (i in 0..11) {
                    val theta = Math.random() * 2 * Math.PI
                    val phi = Math.random() * Math.PI
                    val r = effectRadius * (0.6 + Math.random() * 0.4)
                    val x = r * sin(phi) * cos(theta)
                    val y = r * cos(phi)
                    val z = r * sin(phi) * sin(theta)
                    val from = pos.clone().add(x, y, z)
                    w.spawnParticle(Particle.DUST, from, 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(Color.fromRGB(60, 10, 120), 1.5f), true)
                }

                for (e in pos.getNearbyEntities(effectRadius, effectRadius, effectRadius)) {
                    if (e == player) continue
                    val dist = e.location.distanceSquared(pos)

                    if (!hasDealtInitialDamage && e is LivingEntity) {
                        dealDamage(e, damage * 0.6, player)
                        hasDealtInitialDamage = true
                        e.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 100, 1))
                        w.spawnParticle(Particle.EXPLOSION, e.eyeLocation, 3, 0.5, 0.5, 0.5, 0.0)
                        w.spawnParticle(Particle.DUST, e.eyeLocation, 30, 0.8, 0.8, 0.8, 0.0,
                            Particle.DustOptions(brightPurple, 3.0f), true)
                    }

                    val pullDir = pos.toVector().subtract(e.location.toVector()).normalize()
                    val pullStrength = (1.0 - dist / (effectRadius * effectRadius)).coerceIn(0.05, 0.8)
                    e.velocity = e.velocity.add(pullDir.multiply(pullStrength * 0.3))

                    if (e is LivingEntity) {
                        val lastHit = dotEnts[e.uniqueId] ?: 0L
                        val now = System.currentTimeMillis()
                        if (now - lastHit >= 300) {
                            dealDamage(e, damage * 0.2, player)
                            dotEnts[e.uniqueId] = now
                            w.spawnParticle(Particle.DUST, e.eyeLocation, 15, 0.3, 0.3, 0.3, 0.0,
                                Particle.DustOptions(brightPurple, 2.5f), true)
                        }
                    }
                }

                if (t % 10 == 0) {
                    w.playSound(pos, Sound.BLOCK_PORTAL_AMBIENT, 2.0f, 0.2f)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)
    }

    fun cleanup(player: Player) {
        breathCds.remove(player.uniqueId)
        curseCds.remove(player.uniqueId)
        enhancedCds.remove(player.uniqueId)
        flightCds.remove(player.uniqueId)
        ultimateCds.remove(player.uniqueId)
        ultimateAnimation?.cancel()
        flightActive.remove(player.uniqueId)
        if (player.isOnline && !player.isDead) {
            player.setFlying(false)
            player.setAllowFlight(false)
        }
        cdTasks.entries.removeIf { it.key.startsWith(player.uniqueId.toString()) }
    }
}
