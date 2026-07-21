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
import org.bukkit.attribute.Attribute
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.ShapedRecipe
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
import kotlin.math.sqrt

object HeartCrusher {
    const val MODEL_KEY = "heart_crusher_sword"

    private val slashCds = ConcurrentHashMap<UUID, Long>()
    private val pulseCds = ConcurrentHashMap<UUID, Long>()
    private val ruptureCds = ConcurrentHashMap<UUID, Long>()
    private val armorCds = ConcurrentHashMap<UUID, Long>()
    private val echoCds = ConcurrentHashMap<UUID, Long>()
    private val cdTasks = ConcurrentHashMap<String, BukkitTask>()
    private val damageGuard = ConcurrentHashMap<UUID, UUID>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.IRON_SWORD)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&3&l심장 파쇄자"))
            meta.lore(
                listOf(
                    Essence.legacy("&7워든의 심장으로 만든 파괴적인 검"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l스킬"),
                    Essence.legacy(" &f- &c좌클릭 &7음파 참"),
                    Essence.legacy(" &7  전방 음파 검기 발사"),
                    Essence.legacy(" &7  데미지 &e12 &7| 사거리 &e18m &7| 쿨 &e1초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &c우클릭 &7심장 고동"),
                    Essence.legacy(" &7  주변 적 발광 + 데미지"),
                    Essence.legacy(" &7  데미지 &e14 &7| 반경 &e6m &7| 쿨 &e5초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &5쉬프트+좌클릭 &7심장 파열"),
                    Essence.legacy(" &7  체력 비례 추가 데미지 처형"),
                    Essence.legacy(" &7  기본 &e15 &7| 최대 &e40 &7| 쿨 &e10초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &5쉬프트+우클릭 &7울림의 갑옷"),
                    Essence.legacy(" &7  저항 II + 가시 효과 &e8초"),
                    Essence.legacy(" &7  쿨 &e18초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &dF키 &7파쇄의 메아리"),
                    Essence.legacy(" &7  60도 콘 광역 음파 공격"),
                    Essence.legacy(" &7  데미지 &e45 &7| 사거리 &e14m &7| 쿨 &e45초"),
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

    fun isCrusherItem(item: ItemStack): Boolean {
        if (item.type != Material.IRON_SWORD) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun createRecipe(plugin: Essence): ShapedRecipe {
        val key = NamespacedKey(plugin, "heart_crusher_sword")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape("DWD", "NIN", "DWD")
        recipe.setIngredient('D', Material.DIAMOND_BLOCK)
        recipe.setIngredient('W', RecipeChoice.ExactChoice(WardenHeart.createItem()))
        recipe.setIngredient('N', Material.NETHERITE_BLOCK)
        recipe.setIngredient('I', Material.IRON_SWORD)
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
    //  SKILL 1 — 좌클릭: 음파 참 (projectile slash)
    // ════════════════════════════════════════════

    fun activateSlash(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "음파 참", slashCds)) return false
        val cd = plugin.config.getDouble("weapons.heart_crusher_sword.slash_cooldown", 1.0)
        setCd(player, cd, slashCds)

        val range = plugin.config.getDouble("weapons.heart_crusher_sword.slash_range", 15.0)
        val damage = plugin.config.getDouble("weapons.heart_crusher_sword.slash_damage", 8.0)
        val startLoc = player.eyeLocation
        val dir = startLoc.direction.normalize()
        val w = player.world
        val c = Color.fromRGB(0, 150, 255)

        w.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.0f, 1.5f)

        // Hitbox indicator — beam range line
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(0, 150, 255), 1.5f)
            for (d in 0 until range.toInt() step 2) {
                val pos = startLoc.clone().add(dir.clone().multiply(d.toDouble()))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        val hitEntities = mutableSetOf<UUID>()

        object : BukkitRunnable() {
            var t = 0
            val speed = 1.5
            val maxT = (range / speed).toInt()
            val pos = startLoc.clone()

            override fun run() {
                t++
                if (t > maxT) { cancel(); return }
                pos.add(dir.clone().multiply(speed))

                // Sonic blade particle
                for (i in 0..3) {
                    val a = t * 0.8 + i * Math.PI / 2
                    val r = 0.5
                    val off = pos.clone().add(r * cos(a), r * sin(a) + 0.3, 0.0)
                    w.spawnParticle(Particle.DUST, off, 1, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(c, 2.0f), true)
                    w.spawnParticle(Particle.SONIC_BOOM, off, 1, 0.0, 0.0, 0.0, 0.0)
                }

                val hitRadius = 1.2
                for (e in pos.getNearbyEntities(hitRadius, hitRadius, hitRadius)) {
                    if (e == player || e !is LivingEntity || e.uniqueId in hitEntities) continue
                    dealDamage(e as LivingEntity, damage, player)
                    hitEntities.add(e.uniqueId)
                    val hl = e.location.add(0.0, 1.0, 0.0)
                    w.spawnParticle(Particle.SONIC_BOOM, hl, 5, 0.5, 0.5, 0.5, 0.0)
                    w.spawnParticle(Particle.DUST, hl, 20, 0.5, 0.5, 0.5, 0.0,
                        Particle.DustOptions(c, 2.5f), true)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        startCd(player, "음파 참", cd, slashCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 2 — 우클릭: 심장 고동 (pulse)
    // ════════════════════════════════════════════

    fun activatePulse(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "심장 고동", pulseCds)) return false
        val cd = plugin.config.getDouble("weapons.heart_crusher_sword.pulse_cooldown", 5.0)
        setCd(player, cd, pulseCds)

        val radius = plugin.config.getDouble("weapons.heart_crusher_sword.pulse_radius", 6.0)
        val damage = plugin.config.getDouble("weapons.heart_crusher_sword.pulse_damage", 10.0)
        val w = player.world
        val center = player.location.add(0.0, 0.5, 0.0)
        val c = Color.fromRGB(0, 120, 220)

        w.playSound(player.location, Sound.ENTITY_WARDEN_HEARTBEAT, 2.0f, 0.8f)

        // Hitbox indicator — radius ring
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(0, 120, 220), 1.5f)
            for (p in 0..31) {
                val a = 2 * Math.PI * p / 32
                val pos = center.clone().add(radius * cos(a), 0.0, radius * sin(a))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // Expanding rings
        object : BukkitRunnable() {
            var t = 0
            override fun run() {
                t++
                if (t > 10) { cancel(); return }
                val r = radius * t / 10
                for (p in 0..23) {
                    val a = 2 * Math.PI * p / 24
                    val pos = center.clone().add(r * cos(a), 0.0, r * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 2, 0.0, 0.0, 0.0, 0.0,
                        Particle.DustOptions(c, 2.5f), true)
                    w.spawnParticle(Particle.SONIC_BOOM, pos, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        for (e in w.getNearbyEntities(center, radius, radius, radius)) {
            if (e == player || e !is LivingEntity) continue
            val living = e as LivingEntity
            if (living.location.distanceSquared(center) > radius * radius) continue
            dealDamage(living, damage, player)
            living.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, 100, 0))
            val hl = living.eyeLocation
            w.spawnParticle(Particle.DUST, hl, 25, 0.5, 0.5, 0.5, 0.0,
                Particle.DustOptions(c, 2.5f), true)
        }

        startCd(player, "심장 고동", cd, pulseCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 3 — 쉬프트+좌클릭: 심장 파열 (execute)
    // ════════════════════════════════════════════

    fun activateRupture(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "심장 파열", ruptureCds)) return false
        val cd = plugin.config.getDouble("weapons.heart_crusher_sword.rupture_cooldown", 10.0)
        setCd(player, cd, ruptureCds)

        val range = plugin.config.getDouble("weapons.heart_crusher_sword.rupture_range", 6.0)
        val baseDamage = plugin.config.getDouble("weapons.heart_crusher_sword.rupture_base_damage", 12.0)
        val maxBonus = plugin.config.getDouble("weapons.heart_crusher_sword.rupture_max_bonus", 18.0)
        val w = player.world
        val c = Color.fromRGB(100, 0, 200)

        w.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.0f, 0.6f)

        // Hitbox indicator — 30° cone boundary
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(100, 0, 200), 1.5f)
            val startLoc = player.eyeLocation
            val dir = startLoc.direction.normalize()
            val right = dir.clone().crossProduct(org.bukkit.util.Vector(0, 1, 0)).normalize()
            for (d in 0 until range.toInt() step 2) {
                for (sign in listOf(-1, 1)) {
                    val a = Math.PI / 6 * sign
                    val pos = startLoc.clone()
                        .add(dir.clone().multiply(cos(a) * d))
                        .add(right.clone().multiply(sin(a) * d))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                    w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
        }

        var target: LivingEntity? = null
        var targetDist = range * range

        for (e in w.getNearbyEntities(player.eyeLocation, range, range, range)) {
            if (e == player || e !is LivingEntity) continue
            val living = e as LivingEntity
            val dir = player.eyeLocation.direction.normalize()
            val to = living.location.add(0.0, living.height / 2, 0.0).toVector().subtract(player.eyeLocation.toVector())
            val dsq = to.lengthSquared()
            if (dsq > targetDist || dsq < 0.25) continue
            if (dir.angle(to) > Math.PI / 6) continue
            if (target == null || dsq < targetDist) {
                target = living
                targetDist = dsq
            }
        }

        if (target == null) {
            player.sendActionBar(Essence.legacy("&c[심장 파열] &7대상이 없습니다!"))
            startCd(player, "심장 파열", cd, ruptureCds)
            return true
        }

        val maxHp = target.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        val missingRatio = (maxHp - target.health) / maxHp
        val bonus = (maxBonus * missingRatio).coerceAtLeast(0.0)
        val totalDamage = baseDamage + bonus

        dealDamage(target, totalDamage, player)

        // Visual
        val hl = target.eyeLocation
        w.spawnParticle(Particle.DUST, hl, 30, 0.6, 0.6, 0.6, 0.0,
            Particle.DustOptions(c, 3.0f), true)
        w.spawnParticle(Particle.SONIC_BOOM, hl, 10, 0.5, 0.5, 0.5, 0.0)
        w.spawnParticle(Particle.EXPLOSION, hl, 1, 0.0, 0.0, 0.0, 0.0)
        w.playSound(hl, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.5f, 0.5f)

        player.sendActionBar(Essence.legacy("&d[심장 파열] &7데미지 &e${totalDamage.toInt()} &7(${(missingRatio * 100).toInt()}% 추가)"))

        startCd(player, "심장 파열", cd, ruptureCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 4 — 쉬프트+우클릭: 울림의 갑옷 (armor)
    // ════════════════════════════════════════════

    fun activateArmor(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "울림의 갑옷", armorCds)) return false
        val cd = plugin.config.getDouble("weapons.heart_crusher_sword.armor_cooldown", 18.0)
        setCd(player, cd, armorCds)

        val duration = plugin.config.getInt("weapons.heart_crusher_sword.armor_duration", 6)
        val dt = duration * 20
        val w = player.world

        player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, dt, 1))
        player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, dt, 0))

        val loc = player.location.add(0.0, 1.0, 0.0)
        val c = Color.fromRGB(0, 180, 255)

        w.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.5f, 1.8f)

        // Hitbox indicator — thorns range ring
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(0, 180, 255), 1.5f)
            for (p in 0..31) {
                val a = 2 * Math.PI * p / 32
                val pos = loc.clone().add(3.0 * cos(a), 0.0, 3.0 * sin(a))
                w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // Shield ring
        for (i in 0..35) {
            val a = 2 * Math.PI * i / 36
            val pos = loc.clone().add(2.0 * cos(a), 0.0, 2.0 * sin(a))
            w.spawnParticle(Particle.DUST, pos, 2, 0.0, 0.0, 0.0, 0.0,
                Particle.DustOptions(c, 2.0f), true)
            w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
        }

        // Thorns effect on nearby enemies — task
        object : BukkitRunnable() {
            var t = 0
            override fun run() {
                t++
                if (t > duration) { cancel(); return }
                val radius = 3.0
                for (e in player.getNearbyEntities(radius, radius, radius)) {
                    if (e !is LivingEntity || e == player) continue
                    val hl = e.eyeLocation
                    w.spawnParticle(Particle.DUST, hl, 5, 0.2, 0.2, 0.2, 0.0,
                        Particle.DustOptions(c, 1.5f), true)
                }
            }
        }.runTaskTimer(plugin, 0L, 20L)

        startCd(player, "울림의 갑옷", cd, armorCds)
        return true
    }

    // ════════════════════════════════════════════
    //  SKILL 5 — F키: 파쇄의 메아리 (ultimate echo)
    // ════════════════════════════════════════════

    fun activateEcho(player: Player, plugin: Essence): Boolean {
        if (!checkCd(player, "파쇄의 메아리", echoCds)) return false
        val cd = plugin.config.getDouble("weapons.heart_crusher_sword.echo_cooldown", 45.0)
        setCd(player, cd, echoCds)

        val range = plugin.config.getDouble("weapons.heart_crusher_sword.echo_range", 12.0)
        val damage = plugin.config.getDouble("weapons.heart_crusher_sword.echo_damage", 35.0)
        val startLoc = player.eyeLocation
        val dir = startLoc.direction.normalize()
        val w = player.world
        val c = Color.fromRGB(0, 100, 220)

        w.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 3.0f, 0.4f)
        w.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 3.0f, 0.8f)

        // Hitbox indicator — 60° cone boundary
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hbDust = Particle.DustOptions(Color.fromRGB(0, 100, 220), 1.5f)
            val right = dir.clone().crossProduct(org.bukkit.util.Vector(0, 1, 0)).normalize()
            for (d in 0 until range.toInt() step 2) {
                for (sign in listOf(-1, 1)) {
                    val a = Math.PI / 6 * sign
                    val pos = startLoc.clone()
                        .add(dir.clone().multiply(cos(a) * d))
                        .add(right.clone().multiply(sin(a) * d))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hbDust, true)
                    w.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
        }

        // Cone visual — 60°
        object : BukkitRunnable() {
            var t = 0
            val coneAngle = Math.PI / 3
            override fun run() {
                t++
                if (t > 15) { cancel(); return }
                val beamDist = range * t / 15
                for (d in 0..beamDist.toInt() step 2) {
                    val base = startLoc.clone().add(dir.clone().multiply(d.toDouble()))
                    for (ring in 0..5) {
                        val a = 2 * Math.PI * ring / 6 + t * 0.2
                        val spread = coneAngle * 0.5 * d / range
                        val r = spread * d
                        val pos = base.clone().add(r * cos(a), r * sin(a) * 0.3, 0.0)
                        w.spawnParticle(Particle.DUST, pos, 2, 0.0, 0.0, 0.0, 0.0,
                            Particle.DustOptions(c, 2.0f), true)
                        w.spawnParticle(Particle.SONIC_BOOM, pos, 1, 0.0, 0.0, 0.0, 0.0)
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)

        // Damage in cone
        val affected = HashSet<UUID>()
        for (e in w.getNearbyEntities(startLoc, range, range, range)) {
            if (e == player || e !is LivingEntity) continue
            val to = e.location.add(0.0, e.height / 2, 0.0).toVector().subtract(startLoc.toVector())
            val dsq = to.lengthSquared()
            if (dsq > range * range || dsq < 0.25) continue
            if (dir.angle(to) > Math.PI / 6) continue
            affected.add(e.uniqueId)
            dealDamage(e as LivingEntity, damage, player)

            val hl = e.location.add(0.0, 1.0, 0.0)
            w.spawnParticle(Particle.DUST, hl, 40, 0.8, 0.8, 0.8, 0.0,
                Particle.DustOptions(c, 3.0f), true)
            w.spawnParticle(Particle.SONIC_BOOM, hl, 8, 0.5, 0.5, 0.5, 0.0)
            w.spawnParticle(Particle.EXPLOSION, hl, 1, 0.0, 0.0, 0.0, 0.0)
        }

        player.sendActionBar(Essence.legacy("&b&l[파쇄의 메아리] &7${affected.size}명 타격!"))

        startCd(player, "파쇄의 메아리", cd, echoCds)
        return true
    }

    fun cleanup(player: Player) {
        slashCds.remove(player.uniqueId)
        pulseCds.remove(player.uniqueId)
        ruptureCds.remove(player.uniqueId)
        armorCds.remove(player.uniqueId)
        echoCds.remove(player.uniqueId)
        cdTasks.entries.removeIf { it.key.startsWith(player.uniqueId.toString()) }
    }
}
