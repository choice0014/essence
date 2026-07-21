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
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

object DoomBlade {
    const val MODEL_KEY = "end_of_doom_knife"

    private val slashCds = ConcurrentHashMap<UUID, Long>()
    private val chainCds = ConcurrentHashMap<UUID, Long>()
    private val jumpBeamCds = ConcurrentHashMap<UUID, Long>()
    private val pullCds = ConcurrentHashMap<UUID, Long>()
    private val executeCds = ConcurrentHashMap<UUID, Long>()
    private val cdTasks = ConcurrentHashMap<String, BukkitTask>()
    private val hitEntities = ConcurrentHashMap<Int, MutableSet<UUID>>()
    private val damageGuard = ConcurrentHashMap<UUID, UUID>() // entityUUID → playerUUID
    val noFallPlayers = ConcurrentHashMap.newKeySet<UUID>()
    private var slashOrientation = 0

    fun createItem(): ItemStack {
        val item = ItemStack(Material.NETHERITE_SWORD)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&c&l멸망의 검"))
            meta.lore(
                listOf(
                    Essence.legacy("&7종말을 부르는 어둠의 검"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l스킬"),
                    Essence.legacy(" &f- &c좌클릭 &7멸참"),
                    Essence.legacy(" &7  검기 투사체 발사 (가로/세로/대각선)"),
                    Essence.legacy(" &7  데미지 &e6 &7| 사거리 &e20m &7| 쿨 &e0.5초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &c우클릭 &7영섬"),
                    Essence.legacy(" &7  5m 내 모든 대상 뒤로 순간이동하며 연속 베기"),
                    Essence.legacy(" &7  데미지 &e10 &7| 쿨 &e2.5초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &5쉬프트+좌클릭 &7멸광"),
                    Essence.legacy(" &7  상승 후 16발의 광선을 지면으로 난사"),
                    Essence.legacy(" &7  데미지 &e8 &7| 범위 &e20m &7| 쿨 &e15초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &5쉬프트+우클릭 &7흡혼"),
                    Essence.legacy(" &7  시야 내 최대 5명의 대상을 끌어당김"),
                    Essence.legacy(" &7  데미지 &e6 &7| 쿨 &e10초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &dF키 &7단죄"),
                    Essence.legacy(" &7  바라본 대상 뒤로 순간이동 후 강력한 일격"),
                    Essence.legacy(" &7  데미지 &e60 &7| 엄격 판정 &7| 쿨 &e35초"),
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

    fun isBladeItem(item: ItemStack): Boolean {
        if (item.type != Material.NETHERITE_SWORD) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun createRecipe(plugin: Essence): ShapedRecipe {
        val key = NamespacedKey(plugin, "doom_blade")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape("NEN", "DSD", "NBN")
        recipe.setIngredient('E', RecipeChoice.ExactChoice(EndOfDoom.createItem()))
        recipe.setIngredient('S', Material.NETHERITE_SWORD)
        recipe.setIngredient('N', Material.NETHERITE_BLOCK)
        recipe.setIngredient('D', Material.DIAMOND_BLOCK)
        recipe.setIngredient('B', Material.BLAZE_ROD)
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

    // ── Damage guard: prevents skill damage from being cancelled in onEntityDamage ──

    fun isGuardedDamage(entityUuid: UUID, playerUuid: UUID): Boolean {
        val guard = damageGuard[entityUuid]
        if (guard != null && guard == playerUuid) {
            damageGuard.remove(entityUuid)
            return true
        }
        return false
    }

    private fun dealDamage(entity: LivingEntity, damage: Double, player: Player) {
        damageGuard[entity.uniqueId] = player.uniqueId
        EnchantEffect.damageWithEnchants(entity, player, player.inventory.itemInMainHand, damage)
    }

    // ── Helper: behind-target teleport ──

    private fun teleportBehind(player: Player, target: LivingEntity) {
        val tLoc = target.location
        val behind = tLoc.direction.normalize().multiply(-2.0)
        val tpLoc = tLoc.clone().add(behind)
        tpLoc.y = tLoc.y
        tpLoc.yaw = tLoc.yaw + 180
        tpLoc.pitch = 0f
        // safety: if tp point is inside a block, nudge up
        if (tpLoc.block.type.isSolid) tpLoc.y += 1.0
        if (tpLoc.block.type.isSolid) tpLoc.y += 1.0
        player.teleport(tpLoc)
    }

    private fun teleportBehindStrict(player: Player, target: LivingEntity) {
        val tLoc = target.location
        val toTarget = tLoc.toVector().subtract(player.location.toVector()).normalize()
        val behind = toTarget.multiply(-2.5)
        val tpLoc = tLoc.clone().add(behind)
        tpLoc.y = tLoc.y
        tpLoc.yaw = (-toTarget.angle(Vector(0, 0, -1)) * 180 / Math.PI).toFloat()
        tpLoc.pitch = 0f
        if (tpLoc.block.type.isSolid) {
            tpLoc.y = tLoc.y + 1.0
            if (tpLoc.block.type.isSolid) tpLoc.y = tLoc.y - 1.0
        }
        player.teleport(tpLoc)
    }

    // ── Helper: particle burst ──

    private fun burst(world: org.bukkit.World, loc: Location, color: Color, count: Int, radius: Double) {
        val dust = Particle.DustOptions(color, 2.0f)
        for (i in 0 until count) {
            val a = 2 * Math.PI * i / count
            val r = radius * (0.5 + Math.random() * 0.5)
            val pos = loc.clone().add(r * cos(a), (Math.random() - 0.5) * radius, r * sin(a))
            world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
        }
        world.spawnParticle(Particle.EXPLOSION, loc, 1, 0.0, 0.0, 0.0, 0.0)
    }

    private fun swordBeamParticle(world: org.bukkit.World, pos: Location, orientation: Int, color: Color) {
        val dust = Particle.DustOptions(color, 2.0f)
        val hLen = 1.2
        val vLen = 0.8
        when (orientation % 4) {
            0 -> { // horizontal
                for (i in -1..1) {
                    val p = pos.clone().add(i * hLen * 0.5, 0.0, 0.0)
                    world.spawnParticle(Particle.DUST, p, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                    world.spawnParticle(Particle.SWEEP_ATTACK, p, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
            1 -> { // vertical
                for (i in -1..1) {
                    val p = pos.clone().add(0.0, i * vLen * 0.5, 0.0)
                    world.spawnParticle(Particle.DUST, p, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                    world.spawnParticle(Particle.SWEEP_ATTACK, p, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
            2 -> { // diagonal /
                for (i in -1..1) {
                    val p = pos.clone().add(i * hLen * 0.4, i * vLen * 0.4, 0.0)
                    world.spawnParticle(Particle.DUST, p, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                    world.spawnParticle(Particle.SWEEP_ATTACK, p, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
            3 -> { // diagonal \
                for (i in -1..1) {
                    val p = pos.clone().add(i * hLen * 0.4, -i * vLen * 0.4, 0.0)
                    world.spawnParticle(Particle.DUST, p, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                    world.spawnParticle(Particle.SWEEP_ATTACK, p, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
        }
    }

    // ════════════════════════════════════════════
    //  SKILL 1 — 좌클릭: 검기
    // ════════════════════════════════════════════

    fun activateSlash(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "멸참", slashCds)) return false
        val cd = plugin.config.getDouble("weapons.doom_blade.slash_cooldown", 0.5)
        setCd(player, cd, slashCds)

        val range = plugin.config.getDouble("weapons.doom_blade.slash_range", 20.0)
        val damage = plugin.config.getDouble("weapons.doom_blade.slash_damage", 6.0)
        val startLoc = player.eyeLocation
        val dir = startLoc.direction.normalize()
        val w = player.world
        val c = Color.fromRGB(200, 30, 50)
        val projId = System.identityHashCode(player.uniqueId.toString() + System.nanoTime())
        val hitSet = mutableSetOf<UUID>()
        hitEntities[projId] = hitSet

        val orientation = slashOrientation++
        w.playSound(player.location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.8f)

        object : BukkitRunnable() {
            var dist = 0.0
            override fun run() {
                if (dist > range) { cancel(); hitEntities.remove(projId); return }
                dist += 1.2
                val pos = startLoc.clone().add(dir.clone().multiply(dist))
                swordBeamParticle(w, pos, orientation, c)
                val col = Color.fromRGB(140, 0, 30)
                swordBeamParticle(w, pos.clone().add(0.0, 0.3, 0.0), orientation, col)
                swordBeamParticle(w, pos.clone().add(0.0, -0.3, 0.0), orientation, col)

                for (e in pos.getNearbyLivingEntities(1.2, 1.2, 1.2)) {
                    if (e == player || e.uniqueId in hitSet) continue
                    hitSet.add(e.uniqueId)
                    dealDamage(e, damage, player)
                    burst(w, e.location.add(0.0, 1.0, 0.0), c, 15, 0.6)
                    w.playSound(e.location, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 0.6f)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        startCd(player, "멸참", cd, slashCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 2 — 우클릭: 연속 베기 (chain teleport)
    // ════════════════════════════════════════════

    fun activateChain(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "영섬", chainCds)) return false
        val cd = plugin.config.getDouble("weapons.doom_blade.chain_cooldown", 2.5)
        setCd(player, cd, chainCds)

        val range = plugin.config.getDouble("weapons.doom_blade.chain_range", 5.0)
        val damage = plugin.config.getDouble("weapons.doom_blade.chain_damage", 10.0)
        val w = player.world
        val c = Color.fromRGB(180, 0, 200)

        val targets = player.getNearbyEntities(range, range, range)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != player.uniqueId }
            .sortedBy { it.location.distanceSquared(player.location) }

        if (targets.isEmpty()) {
            player.sendActionBar(Essence.legacy("&c&l[멸망의 검] &7주변에 대상이 없습니다."))
            return false
        }

        w.playSound(player.location, Sound.ENTITY_ENDERMAN_TELEPORT, 1.5f, 0.6f)
        w.playSound(player.location, Sound.ENTITY_WITHER_SHOOT, 1.0f, 0.8f)

        if (player.uniqueId in Essence.hitboxPlayers) {
            for (t in targets) {
                val pos = t.location.add(0.0, 0.5, 0.0)
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                    Particle.DustOptions(Color.fromRGB(255, 0, 255), 1.0f), true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        object : BukkitRunnable() {
            var index = 0
            override fun run() {
                if (index >= targets.size) { cancel(); return }
                val t = targets[index]
                if (!t.isValid || t.isDead) { index++; return }
                index++

                teleportBehind(player, t)
                dealDamage(t, damage, player)
                val hl = t.location.add(0.0, 1.0, 0.0)
                w.spawnParticle(Particle.DUST, hl, 30, 0.6, 0.6, 0.6, 0.0,
                    Particle.DustOptions(c, 3.0f), true)
                w.spawnParticle(Particle.EXPLOSION, hl, 2, 0.5, 0.5, 0.5, 0.0)
                w.spawnParticle(Particle.SWEEP_ATTACK, hl, 15, 0.5, 0.5, 0.5, 0.0)
                w.playSound(t.location, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.5f, 0.5f)
            }
        }.runTaskTimer(plugin, 0L, 4L)

        startCd(player, "영섬", cd, chainCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 3 — 쉬프트+좌클릭: 멸광
    // ════════════════════════════════════════════

    fun activateJumpBeam(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "멸광", jumpBeamCds)) return false
        val cd = plugin.config.getDouble("weapons.doom_blade.jump_beam_cooldown", 15.0)
        setCd(player, cd, jumpBeamCds)

        val beamCount = plugin.config.getInt("weapons.doom_blade.jump_beam_count", 16)
        val damage = plugin.config.getDouble("weapons.doom_blade.jump_beam_damage", 8.0)
        val beamRange = plugin.config.getDouble("weapons.doom_blade.jump_beam_range", 20.0)
        val w = player.world
        val c = Color.fromRGB(180, 60, 255)

        player.velocity = Vector(0.0, 1.8, 0.0)
        w.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_FLAP, 2.0f, 0.3f)
        w.playSound(player.location, Sound.ENTITY_WITHER_SPAWN, 1.5f, 0.3f)

        // Rising ring particles
        object : BukkitRunnable() {
            var t = 0
            override fun run() {
                t++
                if (t > 8) { cancel(); return }
                val r = 1.0 + t * 0.15
                val loc = player.location.add(0.0, 0.5, 0.0)
                for (p in 0..19) {
                    val a = 2 * Math.PI * p / 20
                    val pos = loc.clone().add(r * cos(a), 0.0, r * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(c, 2.0f), true)
                    w.spawnParticle(Particle.ELECTRIC_SPARK, pos, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        // Fire beams shortly after jump
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            val fireLoc = player.location.add(0.0, 1.0, 0.0)
            w.playSound(fireLoc, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.0f, 0.7f)
            w.playSound(fireLoc, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.0f, 0.5f)

            for (i in 0 until beamCount) {
                val a = 2 * Math.PI * i / beamCount
                val pitch = Math.toRadians(60.0 + Math.random() * 25.0)
                val dx = cos(a) * cos(pitch)
                val dz = sin(a) * cos(pitch)
                val dy = -sin(pitch)
                val beamDir = Vector(dx, dy, dz).normalize()
                val projId = System.identityHashCode(fireLoc.toString() + i)
                val hitSet = mutableSetOf<UUID>()
                hitEntities[projId] = hitSet
                val col = Color.fromRGB(140 + (20 * Math.random()).toInt(), 40, 200 + (55 * Math.random()).toInt())

                object : BukkitRunnable() {
                    var dist = 0.0
                    override fun run() {
                        if (dist > beamRange) { cancel(); hitEntities.remove(projId); return }
                        dist += 1.8
                        val pos = fireLoc.clone().add(beamDir.clone().multiply(dist))

                        // Thick beam: 3 parallel traces
                        val up = Vector(0, 1, 0)
                        val rightRaw = beamDir.clone().crossProduct(up)
                        val right = if (rightRaw.lengthSquared() < 0.001) Vector(1, 0, 0) else rightRaw.normalize()
                        val bUp = right.clone().crossProduct(beamDir).normalize()
                        for (offset in -1..1) {
                            val o = offset * 0.6
                            val p = pos.clone().add(right.clone().multiply(o))
                            w.spawnParticle(Particle.DUST, p, 1, 0.0, 0.0, 0.0, 0.0,
                                Particle.DustOptions(col, 2.0f), true)
                            val p2 = pos.clone().add(bUp.clone().multiply(o))
                            w.spawnParticle(Particle.DUST, p2, 1, 0.0, 0.0, 0.0, 0.0,
                                Particle.DustOptions(col, 1.5f), true)
                        }
                        // Core
                        w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0,
                            Particle.DustOptions(Color.fromRGB(255, 200, 255), 2.5f), true)
                        w.spawnParticle(Particle.ELECTRIC_SPARK, pos, 2, 0.1, 0.1, 0.1, 0.0)

                        // Ground impact
                        if (pos.block.type.isSolid) {
                            w.spawnParticle(Particle.DUST, pos, 15, 0.6, 0.3, 0.6, 0.0,
                                Particle.DustOptions(c, 2.5f), true)
                            w.spawnParticle(Particle.EXPLOSION, pos, 1, 0.3, 0.0, 0.3, 0.0)
                        }

                        for (e in pos.getNearbyLivingEntities(1.8, 1.8, 1.8)) {
                            if (e == player || e.uniqueId in hitSet) continue
                            hitSet.add(e.uniqueId)
                            dealDamage(e, damage, player)
                            burst(w, e.location.add(0.0, 1.0, 0.0), c, 20, 0.8)
                            w.playSound(e.location, Sound.ENTITY_WITHER_HURT, 1.5f, 0.5f)
                            e.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 20, 1))
                        }
                    }
                }.runTaskTimer(plugin, 0L, 1L)
            }
        }, 10L)

        noFallPlayers.add(player.uniqueId)
        plugin.server.scheduler.runTaskLater(plugin, Runnable { noFallPlayers.remove(player.uniqueId) }, 100L)

        startCd(player, "멸광", cd, jumpBeamCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 4 — 쉬프트+우클릭: 끌어당기기
    // ════════════════════════════════════════════

    fun activatePull(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "흡혼", pullCds)) return false
        val cd = plugin.config.getDouble("weapons.doom_blade.pull_cooldown", 10.0)
        setCd(player, cd, pullCds)

        val range = plugin.config.getDouble("weapons.doom_blade.pull_range", 15.0)
        val maxTargets = plugin.config.getInt("weapons.doom_blade.pull_max_targets", 5)
        val damage = plugin.config.getDouble("weapons.doom_blade.pull_damage", 6.0)
        val w = player.world
        val c = Color.fromRGB(80, 0, 100)
        val eye = player.eyeLocation
        val dir = eye.direction.normalize()

        w.playSound(player.location, Sound.ENTITY_WITHER_AMBIENT, 2.0f, 0.4f)
        w.playSound(player.location, Sound.BLOCK_PORTAL_TRIGGER, 1.5f, 0.6f)

        // Ray trace to find targeted entities
        val candidates = w.getNearbyEntities(eye, range, range, range)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != player.uniqueId }
            .map { e ->
                val to = e.location.add(0.0, e.height / 2, 0.0).toVector().subtract(eye.toVector())
                val angle = dir.angle(to.normalize())
                Pair(e, angle)
            }
            .filter { it.second < Math.toRadians(60.0) }
            .sortedBy { it.second }
            .take(maxTargets)
            .map { it.first }

        if (candidates.isEmpty()) {
            player.sendActionBar(Essence.legacy("&c&l[멸망의 검] &7바라보는 방향에 대상이 없습니다."))
            return false
        }

        // Visual — tendrils to each target
        val dust = Particle.DustOptions(c, 2.0f)
        for (t in candidates) {
            val from = t.location.add(0.0, 1.0, 0.0)
            val to = player.location.add(0.0, 0.5, 0.0)
            val step = from.clone().toVector().subtract(to.toVector()).multiply(1.0 / 10)
            for (i in 0..10) {
                val pos = to.clone().add(step.clone().multiply(i.toDouble()))
                w.spawnParticle(Particle.DUST, pos, 1, 0.02, 0.02, 0.02, 0.0, dust, true)
                w.spawnParticle(Particle.SOUL, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        for (t in candidates) {
            if (!t.isValid || t.isDead) continue
            val pull = player.location.toVector().subtract(t.location.toVector()).normalize().multiply(1.5)
            pull.y = 0.3
            t.velocity = t.velocity.add(pull)
            dealDamage(t, damage, player)
            val hl = t.location.add(0.0, 1.0, 0.0)
            w.spawnParticle(Particle.DUST, hl, 20, 0.4, 0.4, 0.4, 0.0,
                Particle.DustOptions(Color.fromRGB(120, 0, 140), 2.5f), true)
            w.spawnParticle(Particle.PORTAL, hl, 12, 0.3, 0.3, 0.3, 0.0)
            w.playSound(hl, Sound.ENTITY_WITHER_HURT, 1.5f, 0.4f)
        }

        startCd(player, "흡혼", cd, pullCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 5 — F키: 강제 처형
    // ════════════════════════════════════════════

    fun activateExecute(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "단죄", executeCds)) return false
        val cd = plugin.config.getDouble("weapons.doom_blade.execute_cooldown", 35.0)
        setCd(player, cd, executeCds)

        val range = plugin.config.getDouble("weapons.doom_blade.execute_range", 10.0)
        val w = player.world
        val c = Color.fromRGB(180, 0, 220)

        // Strict ray trace: narrow angle, must be looking directly at the entity
        val eye = player.eyeLocation
        val dir = eye.direction.normalize()
        val candidates = w.getNearbyEntities(eye, range, range, range)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != player.uniqueId }
            .map { e ->
                val center = e.location.add(0.0, e.height / 2, 0.0).toVector()
                val to = center.subtract(eye.toVector())
                val angle = dir.angle(to.normalize())
                Pair(e, angle)
            }
            .filter { it.second < Math.toRadians(8.0) }
            .sortedBy { it.second }

        val target = candidates.firstOrNull()?.first ?: run {
            player.sendActionBar(Essence.legacy("&c&l[멸망의 검] &7정확히 바라본 대상이 없습니다. (5° 이내)"))
            return false
        }

        if (player.uniqueId in Essence.hitboxPlayers) {
            val ht = target.location.add(0.0, 1.0, 0.0)
            w.spawnParticle(Particle.DUST, ht, 5, 0.5, 0.5, 0.5, 0.0,
                Particle.DustOptions(Color.fromRGB(255, 0, 255), 2.0f), true)
        }

        // Charge-up
        w.playSound(player.location, Sound.ENTITY_WITHER_SPAWN, 3.0f, 0.3f)
        w.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.5f, 0.5f)
        for (i in 0..23) {
            val a = 2 * Math.PI * i / 24
            val pos = player.location.add(2.0 * cos(a), 0.5, 2.0 * sin(a))
            w.spawnParticle(Particle.DUST, pos, 2, 0.1, 0.1, 0.1, 0.0,
                Particle.DustOptions(c, 2.5f), true)
            w.spawnParticle(Particle.PORTAL, pos, 3, 0.2, 0.2, 0.2, 0.0)
        }

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!target.isValid || target.isDead) {
                player.sendActionBar(Essence.legacy("&c&l[멸망의 검] &7대상이 이미 사망했습니다."))
                return@Runnable
            }

            teleportBehindStrict(player, target)
            damageGuard[target.uniqueId] = player.uniqueId
            target.damage(10000.0, player)

            // Epic execution visual
            val hl = target.location.add(0.0, 1.0, 0.0)
            w.spawnParticle(Particle.DUST, hl, 60, 1.0, 1.0, 1.0, 0.0,
                Particle.DustOptions(c, 4.0f), true)
            w.spawnParticle(Particle.EXPLOSION, hl, 3, 1.0, 1.0, 1.0, 0.0)
            w.spawnParticle(Particle.ELECTRIC_SPARK, hl, 50, 1.0, 1.0, 1.0, 0.5)
            w.spawnParticle(Particle.SWEEP_ATTACK, hl, 30, 1.0, 1.0, 1.0, 0.0)
            w.playSound(hl, Sound.ENTITY_WITHER_HURT, 3.0f, 0.3f)
            w.playSound(hl, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 0.2f)

            // Slow-mo effect on nearby entities
            val rsq = 8.0 * 8.0
            for (e in player.getNearbyEntities(8.0, 8.0, 8.0)) {
                if (e is LivingEntity && e != player && e != target) {
                    e.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 40, 4))
                    e.addPotionEffect(PotionEffectType.DARKNESS.createEffect(60, 0))
                }
            }
        }, 15L)

        startCd(player, "단죄", cd, executeCds)
        return true
    }

    fun cleanup(player: Player) {
        slashCds.remove(player.uniqueId)
        chainCds.remove(player.uniqueId)
        jumpBeamCds.remove(player.uniqueId)
        pullCds.remove(player.uniqueId)
        executeCds.remove(player.uniqueId)
        cdTasks.entries.removeIf { it.key.startsWith(player.uniqueId.toString()) }
        hitEntities.entries.removeIf { it.value.any { uuid -> uuid == player.uniqueId } }
    }
}
