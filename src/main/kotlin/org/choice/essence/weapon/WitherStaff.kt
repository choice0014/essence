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
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.EntityType
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.WitherSkeleton
import org.bukkit.entity.WitherSkull
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.choice.essence.Essence
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

object WitherStaff {
    const val MODEL_KEY = "wither_staff"
    private val teleportCooldowns = ConcurrentHashMap<UUID, Long>()
    private val slowCooldowns = ConcurrentHashMap<UUID, Long>()
    private val summonCooldowns = ConcurrentHashMap<UUID, Long>()
    private val shadowCooldowns = ConcurrentHashMap<UUID, Long>()
    private val cooldownTasks = ConcurrentHashMap<String, BukkitTask>()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.PAPER)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&8&l위더 스태프"))
            meta.lore(
                listOf(
                    Essence.legacy("&7위더의 어둠의 힘이 깃든 스태프"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l능력"),
                    Essence.legacy(" &f- &c좌클릭 &7위더 해골"),
                    Essence.legacy(" &7  폭발 피해를 주지 않는 위더 해골 발사"),
                    Essence.legacy(" &7  데미지 &e12 &7쿨타임 &e2.0초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &d우클릭 &7어둠의 속박"),
                    Essence.legacy(" &7  주변 적들에게 이동 속도 감소 III 디버프 부여"),
                    Essence.legacy(" &7  지속 &e5초, 쿨타임 &e15.0초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &7쉬프트+&c좌클릭 &7소환술"),
                    Essence.legacy(" &7  위더 스켈레톤 &e2마리 &7소환 (소환사 공격 불가)"),
                    Essence.legacy(" &7  쿨타임 &e30.0초"),
                    Essence.legacy(""),
                    Essence.legacy(" &f- &7쉬프트+&d우클릭 &7그림자 연사"),
                    Essence.legacy(" &7  추적형 그림자 &e12발 &7발사 (벽 통과 불가)"),
                    Essence.legacy(" &7  데미지 &e6 &7쿨타임 &e18.0초"),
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

    // === Left-click: Wither Skull ===

    fun activateWitherSkull(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()

        val cooldownMs = (plugin.config.getDouble("weapons.wither_staff.skull_cooldown", 2.0) * 1000).toLong()
        val expiry = teleportCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "위더 해골", (expiry - now) / 1000.0, teleportCooldowns)
            return false
        }
        teleportCooldowns[uuid] = now + cooldownMs

        val range = plugin.config.getDouble("weapons.wither_staff.wither_teleport_range", 50.0)
        val damage = plugin.config.getDouble("weapons.wither_staff.skull_damage", 12.0)
        val speed = plugin.config.getDouble("weapons.wither_staff.skull_speed", 1.8)

        val witherSkull = player.launchProjectile(WitherSkull::class.java)
        witherSkull.velocity = player.location.direction.normalize().multiply(speed)
        witherSkull.setYield(0f)
        witherSkull.setIsIncendiary(false)
        witherSkull.setGlowing(true)
        witherSkull.persistentDataContainer.set(
            NamespacedKey(plugin, "no_block_damage"),
            PersistentDataType.BYTE,
            1.toByte()
        )

        val witherDust = Particle.DustOptions(Color.fromRGB(60, 40, 0), 1.8f)
        val trailTask = object : BukkitRunnable() {
            override fun run() {
                if (!witherSkull.isValid) { cancel(); return }
                val loc = witherSkull.location
                witherSkull.world.spawnParticle(Particle.DUST, loc, 2, 0.1, 0.1, 0.1, 0.0, witherDust, true)
                witherSkull.world.spawnParticle(Particle.SMOKE, loc, 1, 0.1, 0.1, 0.1, 0.0)
                witherSkull.world.spawnParticle(Particle.SOUL_FIRE_FLAME, loc, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }.runTaskTimer(plugin, 1L, 1L)

        val hitTask = object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                tick++
                if (!witherSkull.isValid || tick > 60) {
                    trailTask.cancel()
                    cancel()
                    return
                }
                val hit = witherSkull.getNearbyEntities(1.0, 1.0, 1.0).firstOrNull { e ->
                    e is LivingEntity && e.uniqueId != uuid
                }
                if (hit is LivingEntity) {
                    EnchantEffect.damageWithEnchants(hit, player, player.inventory.itemInMainHand, damage)

                    val hitTeleportLoc = hit.location.add(0.0, hit.height / 2, 0.0)
                    hit.world.spawnParticle(Particle.EXPLOSION, hitTeleportLoc, 2, 0.5, 0.5, 0.5, 0.0)
                    hit.world.spawnParticle(Particle.DUST, hitTeleportLoc, 15, 0.5, 0.5, 0.5, 0.0,
                        Particle.DustOptions(Color.fromRGB(60, 40, 0), 2.0f), true)
                    hit.world.spawnParticle(Particle.SMOKE, hitTeleportLoc, 10, 0.5, 0.5, 0.5, 0.1)
                    hit.world.spawnParticle(Particle.SOUL_FIRE_FLAME, hitTeleportLoc, 5, 0.2, 0.2, 0.2, 0.0)
                    hit.world.playSound(hitTeleportLoc, Sound.ENTITY_WITHER_HURT, 1.0f, 0.8f)
                    hit.world.playSound(hitTeleportLoc, Sound.BLOCK_PORTAL_TRAVEL, 0.6f, 0.8f)

                    witherSkull.remove()
                    trailTask.cancel()
                    cancel()
                }
            }
        }.runTaskTimer(plugin, 1L, 1L)

        player.world.playSound(player.location, Sound.ENTITY_WITHER_SHOOT, 1.0f, 1.0f)
        player.world.playSound(player.location, Sound.BLOCK_PORTAL_TRAVEL, 0.6f, 1.2f)
        startCooldownDisplay(player, "위더 해골", plugin.config.getDouble("weapons.wither_staff.skull_cooldown", 2.0), teleportCooldowns)
        return true
    }

    // === Right-click: Dark Binding (어둠의 속박) ===

    fun activateSlowAura(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()

        val cooldownMs = (plugin.config.getDouble("weapons.wither_staff.slow_cooldown", 15.0) * 1000).toLong()
        val expiry = slowCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "어둠의 속박", (expiry - now) / 1000.0, slowCooldowns)
            return false
        }
        slowCooldowns[uuid] = now + cooldownMs

        val radius = plugin.config.getDouble("weapons.wither_staff.slow_radius", 8.0)
        val duration = plugin.config.getInt("weapons.wither_staff.slow_duration", 5)
        val amplifier = plugin.config.getInt("weapons.wither_staff.slow_amplifier", 3)

        val loc = player.location.add(0.0, 0.5, 0.0)
        val ringDust = Particle.DustOptions(Color.fromRGB(30, 0, 40), 2.0f)

        // Hitbox indicator — radius boundary ring
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hitboxDust = Particle.DustOptions(Color.fromRGB(120, 0, 160), 1.5f)
            for (p in 0..23) {
                val angle = 2 * Math.PI * p / 24
                val pos = loc.clone().add(radius * Math.cos(angle), 0.1, radius * Math.sin(angle))
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hitboxDust, true)
                player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        for (r in 1..radius.toInt()) {
            for (p in 0 until 16) {
                val angle = 2 * Math.PI * p / 16
                val pos = loc.clone().add(r * cos(angle), 0.0, r * sin(angle))
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, ringDust, true)
                player.world.spawnParticle(Particle.SOUL, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        // 제자리에서 구속 버프 부여
        val entities = player.getNearbyEntities(radius, radius, radius)
        for (entity in entities) {
            if (entity == player || entity !is LivingEntity) continue
            if (entity.location.distanceSquared(player.location) > radius * radius) continue

            entity.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, duration * 20, amplifier))

            val hitLoc = entity.location.add(0.0, entity.height / 2, 0.0)
            player.world.spawnParticle(Particle.DUST, hitLoc, 10, 0.3, 0.3, 0.3, 0.0,
                Particle.DustOptions(Color.fromRGB(20, 0, 30), 1.5f), true)
            player.world.spawnParticle(Particle.SMOKE, hitLoc, 8, 0.3, 0.3, 0.3, 0.05)
            player.world.spawnParticle(Particle.PORTAL, hitLoc, 12, 0.3, 0.3, 0.3, 0.0)
        }

        player.world.playSound(player.location, Sound.ENTITY_WITHER_AMBIENT, 1.5f, 0.5f)
        player.world.playSound(player.location, Sound.BLOCK_PORTAL_AMBIENT, 0.8f, 0.8f)
        startCooldownDisplay(player, "어둠의 속박", plugin.config.getDouble("weapons.wither_staff.slow_cooldown", 15.0), slowCooldowns)
        return true
    }

    // === Shift+Left-click: Summon (소환술) ===

    fun activateSummon(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()

        val cooldownMs = (plugin.config.getDouble("weapons.wither_staff.summon_cooldown", 30.0) * 1000).toLong()
        val expiry = summonCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "소환술", (expiry - now) / 1000.0, summonCooldowns)
            return false
        }
        summonCooldowns[uuid] = now + cooldownMs

        val count = plugin.config.getInt("weapons.wither_staff.summon_count", 2)
        val loc = player.location.add(0.0, 1.0, 0.0)
        val spiralDust = Particle.DustOptions(Color.fromRGB(50, 20, 10), 1.8f)

        for (i in 0..36) {
            val angle = 2 * Math.PI * i / 36
            val pos = loc.clone().add(1.5 * cos(angle), 0.0, 1.5 * sin(angle))
            player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, spiralDust, true)
            player.world.spawnParticle(Particle.SOUL, pos, 2, 0.1, 0.1, 0.1, 0.0)
            player.world.spawnParticle(Particle.SOUL_FIRE_FLAME, pos, 3, 0.2, 0.2, 0.2, 0.0)
        }

        player.world.playSound(player.location, Sound.ENTITY_WITHER_AMBIENT, 1.0f, 0.8f)
        player.world.playSound(player.location, Sound.BLOCK_PORTAL_TRAVEL, 0.8f, 0.6f)

        // WITHER SKELETON 생성 및 소환사 보호 태깅
        for (i in 0 until count) {
            val spawnLoc = player.location.clone().add(0.0, 1.5, 0.0)
            val skele = player.world.spawnEntity(spawnLoc, EntityType.WITHER_SKELETON) as WitherSkeleton
            skele.setAI(true)
            skele.setTarget(null)
            skele.leaveVehicle()
            skele.persistentDataContainer.set(
                NamespacedKey(plugin, "owner_uuid"),
                PersistentDataType.STRING,
                uuid.toString()
            )
            skele.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, 72000, 0))

            // 10초(200틱) 동안 주변 적대/중립/친화 몹을 주기적으로 감지하여 공격 타겟팅 적용
            object : BukkitRunnable() {
                var elapsed = 0
                override fun run() {
                    elapsed += 10
                    if (elapsed >= 200 || !skele.isValid || skele.isDead) {
                        cancel()
                        return
                    }
                    val target = skele.target
                    if (target == null || !target.isValid || target.isDead) {
                        val victim = skele.getNearbyEntities(15.0, 10.0, 15.0)
                            .filterIsInstance<LivingEntity>()
                            .filter {
                                it.uniqueId != uuid &&
                                it.uniqueId != skele.uniqueId &&
                                it.type != EntityType.ARMOR_STAND &&
                                it.type != EntityType.ITEM_DISPLAY &&
                                it.persistentDataContainer.get(NamespacedKey(plugin, "owner_uuid"), PersistentDataType.STRING) != uuid.toString()
                            }
                            .minByOrNull { it.location.distanceSquared(skele.location) }
                        if (victim != null) {
                            skele.target = victim
                        }
                    }
                }
            }.runTaskTimer(plugin, 0L, 10L)

            // 10초(200틱) 후 소멸 로직
            plugin.server.scheduler.runTaskLater(plugin, Runnable {
                if (skele.isValid) {
                    val deathLoc = skele.location.add(0.0, 1.0, 0.0)
                    skele.world.spawnParticle(Particle.SMOKE, deathLoc, 15, 0.3, 0.3, 0.3, 0.05)
                    skele.world.spawnParticle(Particle.DUST, deathLoc, 15, 0.3, 0.3, 0.3, 0.0,
                        Particle.DustOptions(Color.fromRGB(0, 0, 0), 1.5f), true)
                    skele.world.playSound(deathLoc, Sound.ENTITY_WITHER_SKELETON_DEATH, 0.8f, 0.8f)
                    skele.remove()
                }
            }, 200L)
        }

        player.world.playSound(player.location, Sound.ENTITY_WITHER_SPAWN, 1.0f, 1.2f)
        startCooldownDisplay(player, "소환술", plugin.config.getDouble("weapons.wither_staff.summon_cooldown", 30.0), summonCooldowns)
        return true
    }

    // === Shift+Right-click: Shadow Barrage (그림자 연사) ===

    fun activateHomingShadows(player: Player, plugin: Essence): Boolean {
        val uuid = player.uniqueId
        val now = System.currentTimeMillis()

        val cooldownMs = (plugin.config.getDouble("weapons.wither_staff.shadow_cooldown", 18.0) * 1000).toLong()
        val expiry = shadowCooldowns[uuid]
        if (expiry != null && now < expiry) {
            startCooldownDisplay(player, "그림자 연사", (expiry - now) / 1000.0, shadowCooldowns)
            return false
        }
        shadowCooldowns[uuid] = now + cooldownMs

        val shadowCount = plugin.config.getInt("weapons.wither_staff.shadow_count", 12)
        val damage = plugin.config.getDouble("weapons.wither_staff.shadow_damage", 6.0)
        val range = plugin.config.getDouble("weapons.wither_staff.shadow_range", 20.0)
        val speed = 0.8 // 날아가는 속도를 0.8로 부드럽게 조정

        // Hitbox indicator — acquisition range circle
        if (player.uniqueId in Essence.hitboxPlayers) {
            val hitboxDust = Particle.DustOptions(Color.fromRGB(60, 0, 80), 1.5f)
            val center = player.location.add(0.0, 0.1, 0.0)
            for (p in 0..31) {
                val angle = 2 * Math.PI * p / 32
                val pos = center.clone().add(range * Math.cos(angle), 0.0, range * Math.sin(angle))
                player.world.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, hitboxDust, true)
                player.world.spawnParticle(Particle.END_ROD, pos, 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        val targets = player.getNearbyEntities(range, range, range)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != uuid && it.type != EntityType.ARMOR_STAND && it.type != EntityType.WITHER_SKELETON }
            .take(10)

        if (targets.isEmpty()) {
            player.sendMessage(Essence.legacy("&8&l[위더 스태프] &7주변에 대상이 없습니다."))
            return false
        }

        var fired = 0
        val shadowDust = Particle.DustOptions(Color.fromRGB(0, 0, 0), 1.8f) // 검은색 더스트

        object : BukkitRunnable() {
            override fun run() {
                if (fired >= shadowCount) {
                    cancel()
                    return
                }
                val target = targets.randomOrNull()
                if (target == null || !target.isValid || target.isDead) {
                    fired++
                    return
                }

                fired++

                // 투명한 ItemDisplay 마커 생성 (보간 기법 적용으로 부드러운 움직임 연출)
                val marker = player.world.spawn(player.eyeLocation, ItemDisplay::class.java) { id ->
                    id.setItemStack(ItemStack(Material.AIR))
                    id.teleportDuration = 1
                    id.interpolationDuration = 1
                    id.persistentDataContainer.set(NamespacedKey(plugin, "shadow_projectile"), PersistentDataType.BYTE, 1.toByte())
                }

                object : BukkitRunnable() {
                    var t = 0
                    override fun run() {
                        t++
                        if (t > 40 || !target.isValid || target.isDead || !marker.isValid) {
                            if (marker.isValid) marker.remove()
                            cancel()
                            return
                        }

                        val markerLoc = marker.location
                        val targetLoc = target.eyeLocation

                        val dir = targetLoc.toVector().subtract(markerLoc.toVector())
                        if (dir.lengthSquared() < 0.01) {
                            hitTarget(target, damage, player, shadowDust)
                            marker.remove()
                            cancel()
                            return
                        }

                        val vel = dir.normalize().multiply(speed)
                        val nextLoc = markerLoc.add(vel)

                        marker.teleport(nextLoc)

                        // 벽 충돌 체크
                        if (nextLoc.block.type.isSolid) {
                            marker.world.spawnParticle(Particle.SMOKE, nextLoc, 20, 0.3, 0.3, 0.3, 0.1)
                            marker.world.spawnParticle(Particle.DUST, nextLoc, 15, 0.3, 0.3, 0.3, 0.0, shadowDust, true)
                            marker.world.playSound(nextLoc, Sound.BLOCK_STONE_HIT, 0.6f, 0.5f)
                            marker.remove()
                            cancel()
                            return
                        }

                        // 비주얼 선형 보간 파티클 적용 (날아가는 실선 및 어둠의 연기/보라색 궤적 강화)
                        val purpleDust = Particle.DustOptions(Color.fromRGB(40, 0, 80), 1.2f)
                        val steps = 3
                        for (i in 1..steps) {
                            val ratio = i.toDouble() / steps
                            val interpLoc = markerLoc.clone().add(vel.clone().multiply(ratio))
                            marker.world.spawnParticle(Particle.DUST, interpLoc, 1, 0.02, 0.02, 0.02, 0.0, shadowDust, true)
                            marker.world.spawnParticle(Particle.DUST, interpLoc, 1, 0.02, 0.02, 0.02, 0.0, purpleDust, true)
                            marker.world.spawnParticle(Particle.PORTAL, interpLoc, 1, 0.0, 0.0, 0.0, 0.0)
                            marker.world.spawnParticle(Particle.SMOKE, interpLoc, 1, 0.01, 0.01, 0.01, 0.0)
                        }

                        if (nextLoc.distanceSquared(targetLoc) <= 1.5 * 1.5) {
                            hitTarget(target, damage, player, shadowDust)
                            marker.remove()
                            cancel()
                        }
                    }
                }.runTaskTimer(plugin, 1L, 1L)
            }
        }.runTaskTimer(plugin, 0L, 2L)

        player.world.playSound(player.location, Sound.ENTITY_WITHER_SHOOT, 0.8f, 0.4f)
        player.world.playSound(player.location, Sound.ENTITY_WITHER_AMBIENT, 0.6f, 0.3f)
        startCooldownDisplay(player, "그림자 연사", plugin.config.getDouble("weapons.wither_staff.shadow_cooldown", 18.0), shadowCooldowns)
        return true
    }

    private fun hitTarget(target: LivingEntity, damage: Double, player: Player, shadowDust: Particle.DustOptions) {
        EnchantEffect.damageWithEnchants(target, player, player.inventory.itemInMainHand, damage)
        val hitLoc = target.location.add(0.0, target.height / 2, 0.0)
        val purpleDust = Particle.DustOptions(Color.fromRGB(40, 0, 80), 1.5f)

        target.world.spawnParticle(Particle.DUST, hitLoc, 30, 0.4, 0.4, 0.4, 0.05, shadowDust, true)
        target.world.spawnParticle(Particle.DUST, hitLoc, 20, 0.4, 0.4, 0.4, 0.05, purpleDust, true)
        target.world.spawnParticle(Particle.PORTAL, hitLoc, 25, 0.5, 0.5, 0.5, 0.1)
        target.world.spawnParticle(Particle.SONIC_BOOM, hitLoc, 1, 0.0, 0.0, 0.0, 0.0)
        target.world.spawnParticle(Particle.EXPLOSION, hitLoc, 1, 0.0, 0.0, 0.0, 0.0)
        target.world.playSound(hitLoc, Sound.ENTITY_WITHER_HURT, 0.9f, 1.2f)
        target.world.playSound(hitLoc, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.5f)
    }

    fun cleanup(player: Player) {
        val id = player.uniqueId.toString()
        cooldownTasks.entries.removeIf { it.key.startsWith(id) }
        teleportCooldowns.remove(player.uniqueId)
        slowCooldowns.remove(player.uniqueId)
        summonCooldowns.remove(player.uniqueId)
        shadowCooldowns.remove(player.uniqueId)
    }
}