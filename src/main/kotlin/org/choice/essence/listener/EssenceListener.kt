package org.choice.essence.listener

import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.EntityType
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Item
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.WitherSkeleton
import org.bukkit.entity.WitherSkull
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.world.ChunkLoadEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.EntityTargetLivingEntityEvent
import org.bukkit.event.inventory.InventoryPickupItemEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerToggleFlightEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryType
import org.choice.essence.ConfigManager
import org.choice.essence.Essence
import org.choice.essence.altar.AltarGUI
import org.choice.essence.altar.AltarManager
import org.choice.essence.essence.CooldownManager
import org.choice.essence.essence.EssenceType
import org.choice.essence.essence.SkillDef
import org.choice.essence.weapon.Lunaris
import org.choice.essence.weapon.Card
import org.choice.essence.weapon.WardenHeart
import org.choice.essence.weapon.WardenHeartStaff
import org.choice.essence.weapon.WitherStaff
import org.choice.essence.weapon.EndOfDoom
import org.choice.essence.weapon.DoomBlade
import org.choice.essence.weapon.EnchantEffect
import org.choice.essence.weapon.EndOfDoomStaff
import org.choice.essence.weapon.HeartCrusher
import org.choice.essence.weapon.WitherSword
import org.choice.essence.weapon.ForgedNetherStar
import org.choice.essence.weapon.HermesBoots
import org.choice.essence.weapon.DragonChestplate
import org.choice.essence.weapon.MinerHelmet
import org.choice.essence.weapon.LonginusLance
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

class EssenceListener(private val plugin: Essence) : Listener {
    private val backDashCooldowns = ConcurrentHashMap<UUID, Long>()

    @EventHandler
    fun onRightClick(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
        // Only process main hand — offhand events must not re-trigger
        if (event.hand != EquipmentSlot.HAND) return

        val player = event.player
        val item = player.inventory.itemInMainHand
        if (item.type == Material.AIR) return

        // For consumable items (stimpack), check cooldown and let eating handle it
        val consumableType = EssenceType.fromItem(item)
        if (consumableType?.skill?.consumable == true) {
            val remaining = CooldownManager.remaining(player, consumableType)
            if (remaining > 0) {
                player.sendActionBar(Essence.actionBar(consumableType.prefixCode, "&c아직 쿨타임입니다! &e${remaining}초"))
                event.isCancelled = true
                return
            }
            // Allow natural eating — ItemConsumeEvent will handle effects
            return
        }

        if (AltarManager.isAltarItem(item)) {
            if (event.action != Action.RIGHT_CLICK_BLOCK) return
            event.isCancelled = true
            val clicked = event.clickedBlock ?: return
            val targetLoc = clicked.location.add(0.5, 1.0, 0.5)
            if (AltarManager.spawnAltar(targetLoc) != null) {
                item.amount -= 1
                player.sendMessage(Essence.legacy("&5보이드 제단이 설치되었습니다."))
            } else {
                player.sendMessage(Essence.legacy("&c이 위치에는 제단을 설치할 수 없습니다."))
            }
            return
        }

        if (Card.isCardItem(item)) {
            event.isCancelled = true
            Card.shootBarrage(player, plugin)
            return
        }

        if (WardenHeart.isWardenHeartItem(item)) {
            event.isCancelled = true
            WardenHeart.activate(player, plugin)
            return
        }

        if (WardenHeartStaff.isStaffItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                WardenHeartStaff.activateBlessing(player, plugin)
            } else {
                WardenHeartStaff.activateBeam(player, plugin)
            }
            return
        }

        if (WitherStaff.isStaffItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                WitherStaff.activateHomingShadows(player, plugin)
            } else {
                WitherStaff.activateSlowAura(player, plugin)
            }
            return
        }

        if (WitherSword.isSwordItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                WitherSword.activateFury(player, plugin)
            } else {
                WitherSword.activateSkull(player, plugin)
            }
            return
        }

        if (EndOfDoom.isDoomItem(item)) {
            event.isCancelled = true
            EndOfDoom.activate(player, plugin)
            return
        }

        if (EndOfDoomStaff.isStaffItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                EndOfDoomStaff.activateFlight(player, plugin)
            } else {
                EndOfDoomStaff.activateCurse(player, plugin)
            }
            return
        }

        if (HeartCrusher.isCrusherItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                HeartCrusher.activateArmor(player, plugin)
            } else {
                HeartCrusher.activatePulse(player, plugin)
            }
            return
        }

        if (DoomBlade.isBladeItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                DoomBlade.activatePull(player, plugin)
            } else {
                DoomBlade.activateChain(player, plugin)
            }
            return
        }

        if (LonginusLance.isLanceItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                LonginusLance.activateHolyPower(player, plugin)
            } else {
                LonginusLance.activateThrow(player, plugin)
            }
            return
        }

        if (player.isSneaking && Lunaris.isDualWielding(player)) {
            event.isCancelled = true
            Lunaris.activateMoonGuard(player, plugin)
            return
        }

        if (!player.isSneaking && Lunaris.isDualWielding(player)) {
            event.isCancelled = true
            Lunaris.activateDual(player, plugin)
            return
        }

        if (ForgedNetherStar.isForgedNetherStarItem(item)) {
            event.isCancelled = true
            ForgedNetherStar.activateShockwave(player, plugin)
            return
        }

        val type = EssenceType.fromPlayer(player) ?: return

        if (type.blockWithElytra && player.inventory.chestplate.type == Material.ELYTRA) {
            player.sendMessage(Essence.legacy("${type.prefixCode}&c겉날개를 착용 중에는 사용할 수 없습니다!"))
            return
        }

        if (CooldownManager.isOnCooldown(player, type)) return

        event.isCancelled = true

        executeSkill(player, type, type.skill)

        CooldownManager.startCooldown(player, type, type.effectiveCooldown())
    }

    @EventHandler
    fun onAltarInteract(event: PlayerInteractEntityEvent) {
        val isAltar = when (val entity = event.rightClicked) {
            is Interaction -> AltarManager.isAltar(entity)
            is ItemFrame -> AltarManager.isAltar(entity)
            else -> false
        }
        if (!isAltar) return
        event.isCancelled = true
        AltarGUI.open(event.player)
    }

    private fun spawnEssenceParticles(player: Player, type: EssenceType, isDash: Boolean) {
        val w = player.world
        val loc = player.location.add(0.0, 1.0, 0.0)
        val color = when (type) {
            EssenceType.RED, EssenceType.RED_CORRUPTED -> Color.RED
            EssenceType.GOLD, EssenceType.GOLD_CORRUPTED -> Color.fromRGB(255, 215, 0)
            EssenceType.BLUE, EssenceType.BLUE_CORRUPTED -> Color.fromRGB(50, 150, 255)
            EssenceType.HEALTH_STIMPACK -> Color.fromRGB(100, 255, 100)
        }
        val dust = Particle.DustOptions(color, if (type.name.endsWith("_CORRUPTED")) 2.2f else 1.8f)
        // Thick burst at player position (DUST, no GLOW — GLOW collides with Lunaris visually)
        val burstCount = if (type.name.endsWith("_CORRUPTED")) 45 else 30
        w.spawnParticle(Particle.DUST, loc, burstCount, 1.0, 0.6, 1.0, 0.0, dust, true)
        when (type) {
            EssenceType.RED, EssenceType.RED_CORRUPTED -> {
                val dir = player.location.direction.normalize()
                for (i in 0..8) {
                    val pos = player.location.add(dir.clone().multiply(i * 0.4)).add(0.0, 0.5, 0.0)
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                }
            }
            EssenceType.GOLD, EssenceType.GOLD_CORRUPTED -> {
                for (i in 0..360 step 30) {
                    val a = i * Math.PI / 180.0
                    val pos = loc.clone().add(2.0 * cos(a), 0.0, 2.0 * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                }
            }
            EssenceType.BLUE, EssenceType.BLUE_CORRUPTED -> {
                for (i in 0 until 8) {
                    val a = i * 2 * Math.PI / 8
                    val pos = loc.clone().add(1.5 * cos(a), 0.5 * sin(a * 3), 1.5 * sin(a))
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                }
            }
            EssenceType.HEALTH_STIMPACK -> {
                for (i in 0..6) {
                    val dx = (Math.random() - 0.5) * 1.8
                    val dy = Math.random() * 1.0
                    val dz = (Math.random() - 0.5) * 1.8
                    val pos = loc.clone().add(dx, dy, dz)
                    w.spawnParticle(Particle.DUST, pos, 1, 0.0, 0.0, 0.0, 0.0, dust, true)
                }
            }
        }
    }

    private fun executeSkill(player: Player, type: EssenceType, skill: SkillDef) {
        when {
            skill.isDash -> {
                val dir = player.location.direction
                val speed = type.effectiveDashSpeed()
                player.velocity = dir.clone().multiply(speed)
                player.playSound(player.location, skill.sound, 0.6f, 1.2f)
            }
            skill.consumable -> {
                val effects = type.effectiveSkillEffects()
                effects.forEach { effect ->
                    player.addPotionEffect(effect)
                }
                player.playSound(player.location, skill.sound, 0.6f, 1.5f)
                val hand = player.inventory.itemInMainHand
                val newAmount = hand.amount - skill.consumeAmount
                if (newAmount > 0) {
                    hand.setAmount(newAmount)
                    player.inventory.setItemInMainHand(hand)
                } else {
                    player.inventory.setItemInMainHand(ItemStack(Material.AIR))
                }
            }
            else -> {
                val effects = type.effectiveSkillEffects()
                effects.forEach { effect ->
                    player.addPotionEffect(effect)
                }
                player.playSound(player.location, skill.sound, 0.6f, 1.2f)
            }
        }

        if (type.effectiveParticlesEnabled()) {
            spawnEssenceParticles(player, type, skill.isDash)
        }
    }

    @EventHandler
    fun onLeftClick(event: PlayerInteractEvent) {
        if (event.action != Action.LEFT_CLICK_AIR && event.action != Action.LEFT_CLICK_BLOCK) return
        val player = event.player
        val item = player.inventory.itemInMainHand
        if (Lunaris.isLunarisItem(item)) {
            // Main hand has an essence item — don't activate Lunaris
            if (EssenceType.fromPlayer(player) != null) return
            event.isCancelled = true
            if (player.isSneaking) {
                Lunaris.activateMoonSlash(player, plugin)
            } else {
                Lunaris.activate(player, plugin)
            }
            return
        }
        if (Card.isCardItem(item)) {
            if (EssenceType.fromPlayer(player) != null) return
            event.isCancelled = true
            if (player.isSneaking) {
                Card.activateBuff(player, plugin)
            } else {
                Card.shootCard(player, plugin)
            }
            return
        }
        if (WardenHeartStaff.isStaffItem(item)) {
            event.isCancelled = true
            WardenHeartStaff.activateSonicBurst(player, plugin)
        }
        if (WitherStaff.isStaffItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                WitherStaff.activateSummon(player, plugin)
            } else {
                WitherStaff.activateWitherSkull(player, plugin)
            }
            return
        }
        if (WitherSword.isSwordItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                WitherSword.activateDarkRush(player, plugin)
            } else {
                WitherSword.activateSoulSlice(player, plugin)
            }
            return
        }
        if (EndOfDoomStaff.isStaffItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                EndOfDoomStaff.activateEnhancedBeam(player, plugin)
            } else {
                EndOfDoomStaff.activateBreath(player, plugin)
            }
            return
        }
        if (HeartCrusher.isCrusherItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                HeartCrusher.activateRupture(player, plugin)
            } else {
                HeartCrusher.activateSlash(player, plugin)
            }
            return
        }
        if (DoomBlade.isBladeItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                DoomBlade.activateJumpBeam(player, plugin)
            } else {
                DoomBlade.activateSlash(player, plugin)
            }
            return
        }
        if (LonginusLance.isLanceItem(item)) {
            event.isCancelled = true
            if (player.isSneaking) {
                LonginusLance.activateFlash(player, plugin)
            } else {
                LonginusLance.activateStab(player, plugin)
            }
            return
        }

        val leftClickEssence = EssenceType.fromItem(item)
        if (leftClickEssence == EssenceType.RED_CORRUPTED) {
            if (leftClickEssence.blockWithElytra && player.inventory.chestplate.type == Material.ELYTRA) return
            event.isCancelled = true
            val uuid = player.uniqueId
            val now = System.currentTimeMillis()
            val cdMs = 3000L
            val expiry = backDashCooldowns[uuid]
            if (expiry != null && now < expiry) {
                val remaining = (expiry - now) / 1000 + 1
                player.sendActionBar(Essence.actionBar(leftClickEssence.prefixCode, "&c후방 대쉬 쿨타임입니다! &e${remaining}초"))
                return
            }
            backDashCooldowns[uuid] = now + cdMs
            val dir = player.location.direction.normalize().multiply(-leftClickEssence.effectiveDashSpeed())
            player.velocity = dir
            player.playSound(player.location, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.6f, 1.2f)
            CooldownManager.setNoFallDamage(player)
        }
    }

    @EventHandler
    fun onEntityDamage(event: EntityDamageByEntityEvent) {
        // Altar left-click removal
        val damagedInteraction = event.entity as? Interaction
        if (damagedInteraction != null && AltarManager.isAltar(damagedInteraction)) {
            event.isCancelled = true
            AltarManager.removeAltar(damagedInteraction)
            return
        }
        val damagedItemFrame = event.entity as? ItemFrame
        if (damagedItemFrame != null && AltarManager.isAltar(damagedItemFrame)) {
            event.isCancelled = true
            AltarManager.removeAltar(damagedItemFrame)
            return
        }

        val damagedPlayer = event.entity as? Player
        if (damagedPlayer != null && DragonChestplate.hasChestplate(damagedPlayer)) {
            val attacker = event.damager as? LivingEntity
            if (attacker != null) {
                DragonChestplate.reflectDamage(damagedPlayer, attacker, event.damage)
            }
        }

        val player = event.damager as? Player ?: return
        val item = player.inventory.itemInMainHand
        if (WitherStaff.isStaffItem(item)) {
            if (EssenceType.fromPlayer(player) != null) return
            if (!player.isSneaking) {
                WitherStaff.activateWitherSkull(player, plugin)
            }
            return
        }
        if (WitherSword.isSwordItem(item)) {
            if (WitherSword.isGuardedDamage(event.entity.uniqueId, player.uniqueId)) return
            event.isCancelled = true
            WitherSword.activateSoulSlice(player, plugin)
            return
        }
        if (Card.isCardItem(item)) {
            if (EssenceType.fromPlayer(player) != null) return
            val damage = plugin.config.getDouble("weapons.card.card_damage", 4.0)
            event.damage = damage
            val loc = event.entity.location.add(0.0, 1.0, 0.0)
            event.entity.world.spawnParticle(Particle.ELECTRIC_SPARK, loc, 15, 0.3, 0.3, 0.3, 0.1)
            event.entity.world.spawnParticle(Particle.CRIT, loc, 10, 0.3, 0.3, 0.3, 0.1)
            return
        }
        if (EndOfDoomStaff.isStaffItem(item)) {
            if (EndOfDoomStaff.isGuardedDamage(event.entity.uniqueId, player.uniqueId)) return
            event.isCancelled = true
            if (player.isSneaking) {
                EndOfDoomStaff.activateEnhancedBeam(player, plugin)
            } else {
                EndOfDoomStaff.activateBreath(player, plugin)
            }
            return
        }
        if (HeartCrusher.isCrusherItem(item)) {
            if (HeartCrusher.isGuardedDamage(event.entity.uniqueId, player.uniqueId)) return
            event.isCancelled = true
            if (player.isSneaking) {
                HeartCrusher.activateRupture(player, plugin)
            } else {
                HeartCrusher.activateSlash(player, plugin)
            }
            return
        }
        if (DoomBlade.isBladeItem(item)) {
            if (DoomBlade.isGuardedDamage(event.entity.uniqueId, player.uniqueId)) return
            event.isCancelled = true
            DoomBlade.activateSlash(player, plugin)
            return
        }
        if (LonginusLance.isLanceItem(item)) {
            if (LonginusLance.isGuardedDamage(event.entity.uniqueId, player.uniqueId)) return
            event.isCancelled = true
            if (player.isSneaking) {
                LonginusLance.activateFlash(player, plugin)
            } else {
                LonginusLance.activateStab(player, plugin)
            }
            return
        }
        if (!Lunaris.isLunarisItem(item)) return
        if (EssenceType.fromPlayer(player) != null) return
        Lunaris.activate(player, plugin)
        val damageMultiplier = ConfigManager.getLunarisDamageMultiplier()
        val baseAttack = player.getAttribute(Attribute.ATTACK_DAMAGE)?.value ?: 5.0
        event.damage = baseAttack * damageMultiplier
    }

    @EventHandler
    fun onItemFireDamage(event: EntityDamageEvent) {
        val item = event.entity as? Item ?: return
        if (event.cause != EntityDamageEvent.DamageCause.LAVA &&
            event.cause != EntityDamageEvent.DamageCause.FIRE &&
            event.cause != EntityDamageEvent.DamageCause.FIRE_TICK) return
        val stack = item.itemStack
        if (stack.type != Material.PAPER) return
        if (!stack.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return
        val data = stack.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return
        if (data.strings().any { it == "void_shard" || it == "void_orb" }) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onFallDamage(event: EntityDamageEvent) {
        if (event.entity !is Player) return
        if (event.cause != EntityDamageEvent.DamageCause.FALL) return

        val player = event.entity as Player

        if (CooldownManager.consumeNoFallDamage(player)) {
            event.isCancelled = true
            return
        }

        val type = EssenceType.fromPlayer(player)
        if (type != null && type.fallDamageReduction) {
            if (player.inventory.chestplate.type != Material.ELYTRA) {
                event.damage *= type.fallDamageMultiplier
            }
        }
        if (HermesBoots.hasBoots(player)) {
            event.damage *= HermesBoots.fallDamageMultiplier(player.inventory.boots)
        }
        if (player.uniqueId in DoomBlade.noFallPlayers) {
            event.isCancelled = true
            DoomBlade.noFallPlayers.remove(player.uniqueId)
        }
        if (player.uniqueId in EndOfDoomStaff.noFallPlayers) {
            event.isCancelled = true
            EndOfDoomStaff.noFallPlayers.remove(player.uniqueId)
        }
    }

    @EventHandler
    fun onConsume(event: PlayerItemConsumeEvent) {
        val player = event.player
        val type = EssenceType.fromItem(event.item) ?: return

        if (type != EssenceType.HEALTH_STIMPACK) return

        type.effectiveSkillEffects().forEach { effect ->
            player.addPotionEffect(effect)
        }

        player.playSound(player.location, type.skill.sound, 0.6f, 1.5f)
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        EssenceType.refreshInventory(player)
        EssenceType.entries.filter { it.hasRecipe }.forEach { type ->
            player.discoverRecipe(NamespacedKey(plugin, type.recipeKey))
        }
        player.discoverRecipe(NamespacedKey(plugin, "lunaris"))
        player.discoverRecipe(NamespacedKey(plugin, "card"))
        player.discoverRecipe(NamespacedKey(plugin, "warden_heart_staff"))
        player.discoverRecipe(NamespacedKey(plugin, "wither_staff"))
        player.discoverRecipe(NamespacedKey(plugin, "doom_blade"))
        player.discoverRecipe(NamespacedKey(plugin, "end_of_doom_staff"))
        player.discoverRecipe(NamespacedKey(plugin, "heart_crusher_sword"))
        player.discoverRecipe(NamespacedKey(plugin, "wither_sword"))
        player.discoverRecipe(NamespacedKey(plugin, "longinus_lance"))
        player.discoverRecipe(NamespacedKey(plugin, "void_orb"))
        player.discoverRecipe(NamespacedKey(plugin, "void_altar"))
        player.discoverRecipe(NamespacedKey(plugin, "forged_nether_star"))
        player.discoverRecipe(NamespacedKey(plugin, "hermes_boots"))
        player.discoverRecipe(NamespacedKey(plugin, "dragon_chestplate"))
        player.discoverRecipe(NamespacedKey(plugin, "miner_helmet"))

        if (HermesBoots.hasBoots(player)) {
            player.allowFlight = true
        }
    }

    @EventHandler
    fun onToggleFlight(event: PlayerToggleFlightEvent) {
        if (!HermesBoots.hasBoots(event.player)) return
        event.isCancelled = true
        HermesBoots.doubleJump(event.player)
    }

    @EventHandler
    fun onPlayerMove(event: PlayerMoveEvent) {
        val player = event.player
        if (!HermesBoots.hasBoots(player)) return
        if (player.isOnGround && !player.allowFlight) {
            player.allowFlight = true
        }
    }

    @EventHandler
    fun onInventoryPickup(event: InventoryPickupItemEvent) {
        val item = event.item.itemStack
        if (Card.isCardItem(item) || WardenHeart.isWardenHeartItem(item) || WardenHeartStaff.isStaffItem(item) || WitherStaff.isStaffItem(item) || WitherSword.isSwordItem(item) || EndOfDoomStaff.isStaffItem(item) || EndOfDoom.isDoomItem(item) || DoomBlade.isBladeItem(item) || HeartCrusher.isCrusherItem(item) || LonginusLance.isLanceItem(item) || ForgedNetherStar.isForgedNetherStarItem(item) || (EssenceType.fromItem(item)?.modelDataKey?.let { it != "health_stimpack" } == true)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onEntityDeath(event: EntityDeathEvent) {
        if (event.entity.type == EntityType.ENDER_DRAGON) {
            if (Math.random() < 0.25) {
                event.entity.world.dropItemNaturally(event.entity.location, EndOfDoom.createItem())
            }
            return
        }
        if (event.entity.type != EntityType.WARDEN) return
        if (Math.random() < 0.5) {
            event.entity.world.dropItemNaturally(event.entity.location, WardenHeart.createItem())
        }
    }

    @EventHandler
    fun onSwapHands(event: PlayerSwapHandItemsEvent) {
        val player = event.player
        if (EndOfDoomStaff.isStaffItem(player.inventory.itemInMainHand) ||
            EndOfDoomStaff.isStaffItem(event.offHandItem)) {
            event.isCancelled = true
            EndOfDoomStaff.activateUltimate(player, plugin)
            return
        }
        if (HeartCrusher.isCrusherItem(player.inventory.itemInMainHand) ||
            HeartCrusher.isCrusherItem(event.offHandItem)) {
            event.isCancelled = true
            HeartCrusher.activateEcho(player, plugin)
            return
        }
        if (DoomBlade.isBladeItem(player.inventory.itemInMainHand) ||
            DoomBlade.isBladeItem(event.offHandItem)) {
            event.isCancelled = true
            DoomBlade.activateExecute(player, plugin)
            return
        }
        if (LonginusLance.isLanceItem(player.inventory.itemInMainHand) ||
            LonginusLance.isLanceItem(event.offHandItem)) {
            event.isCancelled = true
            LonginusLance.activateDivineDescent(player, plugin)
        }
    }

    @EventHandler
    fun onDragonEggPlace(event: BlockPlaceEvent) {
        if (event.block.type == Material.DRAGON_EGG) {
            plugin.dragonEggTask?.track(event.block.location)
        }
    }

    @EventHandler
    fun onDragonEggBreak(event: BlockBreakEvent) {
        if (event.block.type == Material.DRAGON_EGG) {
            plugin.dragonEggTask?.untrack(event.block.location)
        }
    }

    @EventHandler
    fun onChunkLoad(event: ChunkLoadEvent) {
        if (event.isNewChunk) return
        plugin.dragonEggTask?.scanChunk(event.chunk)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        CooldownManager.cleanup(event.player)
        Lunaris.cleanup(event.player)
        Card.cleanup(event.player)
        WardenHeart.cleanup(event.player)
        WardenHeartStaff.cleanup(event.player)
        WitherStaff.cleanup(event.player)
        EndOfDoom.cleanup(event.player)
        DoomBlade.cleanup(event.player)
        EndOfDoomStaff.cleanup(event.player)
        HeartCrusher.cleanup(event.player)
        ForgedNetherStar.cleanup(event.player)
        backDashCooldowns.remove(event.player.uniqueId)
        WitherSword.cleanup(event.player)
        LonginusLance.cleanup(event.player)
        event.player.allowFlight = false
    }

    @EventHandler
    fun onEntityExplode(event: EntityExplodeEvent) {
        val skull = event.entity as? WitherSkull ?: return
        if (skull.persistentDataContainer.has(NamespacedKey(plugin, "no_block_damage"), PersistentDataType.BYTE)) {
            event.blockList().clear()
        }
    }

    @EventHandler
    fun onEntityTarget(event: EntityTargetLivingEntityEvent) {
        val entity = event.entity as? LivingEntity ?: return
        val target = event.target as? LivingEntity ?: return
        val entityOwner = entity.persistentDataContainer.get(
            NamespacedKey(plugin, "owner_uuid"),
            PersistentDataType.STRING
        ) ?: return

        // 타겟이 플레이어이고, 그 플레이어가 소환사면 취소
        if (target is Player) {
            if (target.uniqueId.toString() == entityOwner) {
                event.isCancelled = true
                return
            }
        }

        // 타겟이 소환수이고, 그 주인이 동일하면 취소 (소환수 간 팀킬 타겟팅 방지)
        val targetOwner = target.persistentDataContainer.get(
            NamespacedKey(plugin, "owner_uuid"),
            PersistentDataType.STRING
        )
        if (entityOwner == targetOwner) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onSummonDamage(event: EntityDamageByEntityEvent) {
        val damager = event.damager as? LivingEntity ?: return
        val entity = event.entity as? LivingEntity ?: return

        val damagerOwner = damager.persistentDataContainer.get(
            NamespacedKey(plugin, "owner_uuid"),
            PersistentDataType.STRING
        )
        val entityOwner = entity.persistentDataContainer.get(
            NamespacedKey(plugin, "owner_uuid"),
            PersistentDataType.STRING
        )

        // 소환사와 소환수 간 대미지 면제
        if (damager is Player && entityOwner == damager.uniqueId.toString()) {
            event.isCancelled = true
            return
        }
        if (entity is Player && damagerOwner == entity.uniqueId.toString()) {
            event.isCancelled = true
            return
        }

        // 동일 주인의 소환수끼리 공격 대미지 차단 (소환수 간 팀킬 대미지 방지)
        if (damagerOwner != null && damagerOwner == entityOwner) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        if (event.inventory.type != InventoryType.MERCHANT) return
        val item = event.currentItem ?: return
        if (isCustomItem(item)) {
            event.isCancelled = true
        }
    }

    private fun isCustomItem(item: ItemStack?): Boolean {
        if (item == null || item.type == Material.AIR) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it.isNotEmpty() }
    }
}
