package org.choice.essence.weapon

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

object LonginusLance {
    const val MODEL_KEY = "longinus_lance"

    private val stabCds = ConcurrentHashMap<UUID, Long>()
    private val throwCds = ConcurrentHashMap<UUID, Long>()
    private val flashCds = ConcurrentHashMap<UUID, Long>()
    private val holyPowerCds = ConcurrentHashMap<UUID, Long>()
    private val divineDescentCds = ConcurrentHashMap<UUID, Long>()
    private val cdTasks = ConcurrentHashMap<String, BukkitTask>()

    data class StuckSpear(
        val location: Location,
        val display: ItemDisplay,
        var expireTask: BukkitTask?,
        var active: Boolean
    )
    private val stuckSpears = ConcurrentHashMap<UUID, StuckSpear>()

    data class DivineDescentState(
        val haloTask: BukkitTask,
        val auraTask: BukkitTask,
        val endTime: Long,
        var active: Boolean
    )
    private val divineDescentStates = ConcurrentHashMap<UUID, DivineDescentState>()

    private val damageGuard = ConcurrentHashMap<UUID, UUID>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.DIAMOND_SWORD)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&6&l롱기누스의 창"))
            meta.lore(
                listOf(
                    Essence.legacy("&7성스러운 힘이 깃든 창,"),
                    Essence.legacy("&7롱기누스의 창은 신성한 힘을 지닌"),
                    Essence.legacy("&7전설적인 무기입니다."),
                    Essence.legacy(""),
                    Essence.legacy("&6&l능력"),
                    Essence.legacy(" &f- &e좌클릭 &7: 찌르기 &8(25딜, 쿨 3초)"),
                    Essence.legacy(" &f- &e우클릭 &7: 투척 &8(10딜, 쿨 12.5초)"),
                    Essence.legacy(" &f- &e쉬프트+좌클릭 &7: 신의 섬광 &8(쿨 17.5초)"),
                    Essence.legacy(" &f- &e쉬프트+우클릭 &7: 성스러운 힘 &8(쿨 22.5초)"),
                    Essence.legacy(" &f- &eF &7: 신의 강림 &8(힘4/저항4/신속3/점프3/날개, 40초, 쿨 60초)"),
                    Essence.legacy("     &7종료 후 5초간 구속5/나약함3/독2"),
                    Essence.legacy(""),
                    Essence.legacy("&7&o\"내가 곧 진리요, 생명이니…\""),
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

    fun isLanceItem(item: ItemStack): Boolean {
        if (item.type != Material.DIAMOND_SWORD) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun isInDivineDescent(player: Player): Boolean {
        val state = divineDescentStates[player.uniqueId] ?: return false
        return state.active && System.currentTimeMillis() < state.endTime
    }

    fun registerRecipe(plugin: Essence) {
        val key = NamespacedKey(plugin, "longinus_lance")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape("NDN", "DSD", "NDN")
        recipe.setIngredient('N', Material.NETHERITE_BLOCK)
        recipe.setIngredient('D', Material.DIAMOND_BLOCK)
        recipe.setIngredient('S', Material.DIAMOND_SWORD)
        plugin.server.addRecipe(recipe)
    }

    // ── Cooldown ──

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

    // ── Damage ──

    private fun dealDamage(entity: LivingEntity, damage: Double, player: Player) {
        damageGuard[entity.uniqueId] = player.uniqueId
        val buff = if (isInDivineDescent(player)) 2.5 else 1.0
        EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damage * buff)
    }

    fun isGuardedDamage(entityUuid: UUID, playerUuid: UUID): Boolean {
        val guard = damageGuard[entityUuid]
        if (guard != null && guard == playerUuid) {
            damageGuard.remove(entityUuid)
            return true
        }
        return false
    }

    // ── Skill: 찌르기 (Stab) ──

    fun activateStab(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "찌르기", stabCds)) return false
        setCd(player, 3.0, stabCds)

        val baseDmg = if (isInDivineDescent(player)) 50.0 else 25.0

        val eye = player.eyeLocation
        val dir = eye.direction.normalize()

        player.world.playSound(player.location, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.3f)
        player.world.playSound(player.location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.3f)

        val hitSet = HashSet<UUID>()
        for (step in 1..5) {
            val pos = eye.clone().add(dir.clone().multiply(step.toDouble()))
            player.world.spawnParticle(
                Particle.CRIT, pos, 3, 0.2, 0.2, 0.2, 0.1, null, true
            )
            player.world.spawnParticle(
                Particle.DUST, pos, 5, 0.2, 0.2, 0.2, 0.0,
                Particle.DustOptions(Color.fromRGB(255, 215, 0), 1.5f), true
            )
            for (entity in pos.getNearbyLivingEntities(0.8, 0.8, 0.8)) {
                if (entity == player || entity.uniqueId in hitSet) continue
                hitSet.add(entity.uniqueId)
                dealDamage(entity, baseDmg, player)
                entity.world.spawnParticle(
                    Particle.EXPLOSION, entity.location.add(0.0, 1.0, 0.0), 5, 0.5, 0.5, 0.5, 0.1, null, true
                )
            }
        }
        return true
    }

    // ── Skill: 투척 (Throw) ──

    fun activateThrow(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "투척", throwCds)) return false
        setCd(player, 12.5, throwCds)

        val eye = player.eyeLocation
        val dir = eye.direction.normalize()
        val dmg = if (isInDivineDescent(player)) 30.0 else 10.0

        val display = player.world.spawn(eye, ItemDisplay::class.java)
        display.setItemStack(createItem())
        display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND)
        display.setRotation(player.location.yaw, 0f)
        display.setTransformation(Transformation(
            Vector3f(),
            Quaternionf().rotateY(Math.toRadians(180.0).toFloat()),
            Vector3f(0.8f, 0.8f, 0.8f),
            Quaternionf(),
        ))
        display.setInterpolationDuration(1)
        display.setTeleportDuration(1)

        val maxDist = 20.0

        player.world.playSound(player.location, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f)
        player.world.playSound(player.location, Sound.ENTITY_BREEZE_JUMP, 1.0f, 0.8f)

        object : BukkitRunnable() {
            var dist = 0.0
            var pos = eye.clone().also { it.pitch = 0f }
            var stuck = false
            var landTime = 0

            override fun run() {
                if (stuck) {
                    landTime++
                    if (landTime >= 100) {
                        player.world.spawnParticle(
                            Particle.SMOKE, pos, 20, 0.5, 0.3, 0.5, 0.03, null, true
                        )
                        display.remove()
                        val spear = stuckSpears[player.uniqueId]
                        if (spear != null && spear.location == pos) {
                            spear.active = false
                            spear.expireTask?.cancel()
                            stuckSpears.remove(player.uniqueId)
                        }
                        cancel()
                        return
                    }
                    if (landTime == 1) {
                        player.world.spawnParticle(
                            Particle.SMOKE, pos, 30, 0.8, 0.2, 0.8, 0.05, null, true
                        )
                        player.world.playSound(pos, Sound.BLOCK_FIRE_EXTINGUISH, 0.5f, 0.3f)
                    }
                    return
                }

                val step = dir.clone().multiply(1.2)
                pos.add(step)
                dist += 1.2

                if (dist > maxDist || pos.block.type.isSolid) {
                    stuck = true
                    landTime = 0
                    val stickLoc = pos.clone()
                    display.teleport(stickLoc)
                    display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND)
                    display.setTransformation(Transformation(
                        Vector3f(),
                        Quaternionf().rotateY(Math.toRadians(180.0).toFloat()),
                        Vector3f(0.8f, 0.8f, 0.8f),
                        Quaternionf(),
                    ))
                    stuckSpears[player.uniqueId] = StuckSpear(
                        location = stickLoc,
                        display = display,
                        expireTask = null,
                        active = true
                    )
                    val expireTask = plugin.server.scheduler.runTaskLater(plugin, Runnable {
                        val spear = stuckSpears[player.uniqueId]
                        if (spear != null && spear.active) {
                            player.world.spawnParticle(
                                Particle.SMOKE, stickLoc, 20, 0.5, 0.3, 0.5, 0.03, null, true
                            )
                            display.remove()
                            stuckSpears.remove(player.uniqueId)
                        }
                    }, 100L)
                    val spear = stuckSpears[player.uniqueId]
                    if (spear != null) spear.expireTask = expireTask
                    return
                }

                display.teleport(pos)
                player.world.spawnParticle(
                    Particle.DUST, pos, 8, 0.2, 0.2, 0.2, 0.0,
                    Particle.DustOptions(Color.fromRGB(255, 255, 100), 2.0f), true
                )
                player.world.spawnParticle(
                    Particle.FLAME, pos, 2, 0.1, 0.1, 0.1, 0.01, null, true
                )

                for (entity in pos.getNearbyLivingEntities(1.0, 1.0, 1.0)) {
                    if (entity == player) continue
                    dealDamage(entity, dmg, player)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)
        return true
    }

    // ── Skill: 신의 섬광 (Divine Flash) ──

    fun activateFlash(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "신의 섬광", flashCds)) return false
        val spear = stuckSpears[player.uniqueId]
        if (spear == null || !spear.active) {
            player.sendActionBar(Essence.legacy("&c&l[롱기누스의 창] &7꽂혀있는 창이 없습니다."))
            return false
        }
        setCd(player, 17.5, flashCds)

        val spearLoc = spear.location
        val radius = 10.0
        val boltDmg = if (isInDivineDescent(player)) 25.0 else 10.0

        player.world.playSound(spearLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2.0f, 0.8f)
        player.world.playSound(spearLoc, Sound.ENTITY_ENDERMAN_SCREAM, 2.0f, 0.5f)

        val targets = spearLoc.world.getNearbyLivingEntities(spearLoc, radius).filter {
            it != player && it.location.distance(spearLoc) <= radius
        }

        val tick = System.currentTimeMillis() / 50
        object : BukkitRunnable() {
            var t = 0
            override fun run() {
                if (t > 20) {
                    for (entity in targets) {
                        entity.world.strikeLightning(entity.location)
                        entity.world.spawnParticle(
                            Particle.EXPLOSION, entity.location.add(0.0, 1.0, 0.0), 10, 1.0, 1.0, 1.0, 0.2, null, true
                        )
                        dealDamage(entity, boltDmg, player)
                    }
                    cancel(); return
                }
                val a = tick * 0.2 + t * 0.3
                for (i in 0..23) {
                    val phi = a + i * Math.PI / 12.0
                    val r = radius * 0.8
                    val x = r * cos(phi)
                    val z = r * sin(phi)
                    val p = spearLoc.clone().add(x, 0.5, z)
                    player.world.spawnParticle(
                        Particle.DUST, p, 3, 0.1, 0.1, 0.1, 0.0,
                        Particle.DustOptions(Color.fromRGB(255, 255, 200), 2.5f), true
                    )
                    player.world.spawnParticle(
                        Particle.ELECTRIC_SPARK, p, 2, 0.1, 0.1, 0.1, 0.05, null, true
                    )
                }
                t++
            }
        }.runTaskTimer(plugin, 0L, 1L)

        spear.active = false
        spear.display.remove()
        spear.expireTask?.cancel()
        return true
    }

    // ── Skill: 성스러운 힘 (Holy Power) ──

    fun activateHolyPower(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "성스러운 힘", holyPowerCds)) return false
        setCd(player, 22.5, holyPowerCds)

        val buffAmp = if (isInDivineDescent(player)) 3 else 1

        player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, 300, buffAmp, true, false, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, 300, buffAmp, true, false, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 300, buffAmp, true, false, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.INSTANT_HEALTH, 1, 0, true, false, true))

        player.world.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.5f)
        player.world.playSound(player.location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.8f)
        player.world.playSound(player.location, Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1.0f, 1.2f)

        val auraDmg = if (isInDivineDescent(player)) 12.0 else 4.0
        val auraRadius = 5.0

        val auraTask = object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                if (tick >= 15 || !player.isOnline) { cancel(); return }
                tick++
                val loc = player.location
                player.world.spawnParticle(
                    Particle.DUST, loc.add(0.0, 0.5, 0.0), 30, auraRadius, 0.3, auraRadius, 0.0,
                    Particle.DustOptions(Color.fromRGB(255, 215, 0), 1.5f), true
                )
                player.world.spawnParticle(
                    Particle.END_ROD, loc.clone(), 15, auraRadius, 0.3, auraRadius, 0.02, null, true
                )
                for (entity in loc.world.getNearbyLivingEntities(loc, auraRadius)) {
                    if (entity == player) continue
                    if (entity.location.distance(loc) > auraRadius) continue
                    dealDamage(entity, auraDmg, player)
                    entity.world.spawnParticle(
                        Particle.EXPLOSION, entity.location.add(0.0, 1.0, 0.0), 3, 0.5, 0.5, 0.5, 0.1, null, true
                    )
                }
            }
        }.runTaskTimer(plugin, 20L, 20L)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            auraTask.cancel()
        }, 300L)

        return true
    }

    // ── Skill: 신의 강림 (Divine Descent / F key) ──

    fun activateDivineDescent(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "신의 강림", divineDescentCds)) return false
        setCd(player, 60.0, divineDescentCds)

        player.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, 800, 3, true, false, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 800, 2, true, false, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, 800, 3, true, false, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.JUMP_BOOST, 800, 2, true, false, true))

        player.allowFlight = true
        player.world.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.0f, 0.5f)
        player.world.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.0f, 0.8f)
        player.world.playSound(player.location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.0f, 0.3f)
        player.sendMessage(Essence.legacy("&6&l[롱기누스의 창] &f신의 강림! 40초간 모든 능력이 향상됩니다."))

        val endTime = System.currentTimeMillis() + 40000

        val haloTask = object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                if (!player.isOnline || System.currentTimeMillis() >= endTime) {
                    cancel(); return
                }
                tick++
                val loc = player.location.add(0.0, 2.2, 0.0)
                val a = tick * 0.2
                for (i in 0..5) {
                    val phi = a + i * Math.PI / 3.0
                    val x = 0.5 * cos(phi)
                    val z = 0.5 * sin(phi)
                    player.world.spawnParticle(
                        Particle.DUST, loc.clone().add(x, 0.0, z), 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(Color.fromRGB(255, 215, 0), 2.5f), true
                    )
                    player.world.spawnParticle(
                        Particle.FLAME, loc.clone().add(x, 0.0, z), 1, 0.0, 0.0, 0.0, 0.01, null, true
                    )
                }
                if (tick % 100 == 0) {
                    player.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, 800, 3, true, false, true))
                    player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 800, 2, true, false, true))
                    player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, 800, 3, true, false, true))
                    player.addPotionEffect(PotionEffect(PotionEffectType.JUMP_BOOST, 800, 2, true, false, true))
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        val auraTask = object : BukkitRunnable() {
            override fun run() {
                if (!player.isOnline || System.currentTimeMillis() >= endTime) {
                    cancel(); return
                }
                val loc = player.location
                player.world.spawnParticle(
                    Particle.DUST, loc.add(0.0, 1.0, 0.0), 15, 1.5, 0.5, 1.5, 0.0,
                    Particle.DustOptions(Color.fromRGB(255, 255, 200), 1.5f), true
                )
                player.world.spawnParticle(
                    Particle.END_ROD, loc.clone(), 10, 1.5, 0.5, 1.5, 0.02, null, true
                )
                for (entity in loc.world.getNearbyLivingEntities(loc, 4.0)) {
                    if (entity == player) continue
                    dealDamage(entity, 3.0, player)
                }
            }
        }.runTaskTimer(plugin, 0L, 20L)

        divineDescentStates[player.uniqueId] = DivineDescentState(
            haloTask = haloTask,
            auraTask = auraTask,
            endTime = endTime,
            active = true
        )

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            val state = divineDescentStates[player.uniqueId]
            if (state != null && state.active) {
                if (player.isOnline) {
                    player.allowFlight = false
                    player.isFlying = false
                    player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 100, 4))
                    player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 100, 2))
                    player.addPotionEffect(PotionEffect(PotionEffectType.POISON, 100, 1))
                    player.sendMessage(Essence.legacy("&c&l[롱기누스의 창] &7신의 강림의 여파로 약화되었습니다! (5초간 구속/나약함/독)"))
                }
                state.active = false
                state.haloTask.cancel()
                state.auraTask.cancel()
                divineDescentStates.remove(player.uniqueId)
            }
        }, 800L)

        return true
    }

    // ── Cleanup ──

    fun cleanup(player: Player) {
        val uid = player.uniqueId
        stabCds.remove(uid)
        throwCds.remove(uid)
        flashCds.remove(uid)
        holyPowerCds.remove(uid)
        divineDescentCds.remove(uid)
        listOf("찌르기", "투척", "신의 섬광", "성스러운 힘", "신의 강림").forEach { name ->
            cdTasks.remove("$uid:$name")?.cancel()
        }

        val spear = stuckSpears.remove(uid)
        if (spear != null) {
            spear.expireTask?.cancel()
            if (spear.display.isValid) spear.display.remove()
        }

        val state = divineDescentStates.remove(uid)
        if (state != null && state.active) {
            state.haloTask.cancel()
            state.auraTask.cancel()
            if (player.isOnline) {
                player.allowFlight = false
                player.isFlying = false
            }
        }

        damageGuard.values.removeAll { it == uid }
    }
}
