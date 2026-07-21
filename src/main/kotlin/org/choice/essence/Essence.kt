package org.choice.essence

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.plugin.java.JavaPlugin
import org.choice.essence.essence.EssenceType
import org.choice.essence.essence.PassiveTask
import org.choice.essence.listener.EssenceListener
import org.choice.essence.weapon.Lunaris
import org.choice.essence.weapon.Card
import org.choice.essence.weapon.WardenHeart
import org.choice.essence.weapon.WardenHeartStaff
import org.choice.essence.weapon.WitherStaff
import org.choice.essence.weapon.EndOfDoom
import org.choice.essence.weapon.DoomBlade
import org.choice.essence.weapon.EndOfDoomStaff
import org.choice.essence.weapon.HeartCrusher
import org.choice.essence.weapon.WitherSword
import org.choice.essence.weapon.ForgedNetherStar
import org.choice.essence.weapon.HermesBoots
import org.choice.essence.weapon.DragonChestplate
import org.choice.essence.weapon.MinerHelmet
import org.choice.essence.weapon.LonginusLance
import org.choice.essence.weapon.EnchantEffect
import org.choice.essence.altar.AltarGUI
import org.choice.essence.altar.AltarManager
import org.bukkit.inventory.RecipeChoice
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffectType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class Essence : JavaPlugin() {

    var dragonEggTask: DragonEggShardTask? = null
        private set

    override fun onEnable() {
        instance = this
        saveDefaultConfig()

        EssenceType.entries.filter { it.hasRecipe }.forEach { it.registerRecipe(this) }

        val lunarisKey = NamespacedKey(this, "lunaris")
        val lunarisRecipe = ShapedRecipe(lunarisKey, Lunaris.createItem())
        lunarisRecipe.shape(
            "NDN",
            "DSD",
            "NDN"
        )
        lunarisRecipe.setIngredient('N', Material.NETHERITE_INGOT)
        lunarisRecipe.setIngredient('D', Material.DIAMOND_BLOCK)
        lunarisRecipe.setIngredient('S', Material.STONE_SWORD)
        server.addRecipe(lunarisRecipe)

        val cardKey = NamespacedKey(this, "card")
        val cardRecipe = ShapedRecipe(cardKey, Card.createItem())
        cardRecipe.shape(
            " P ",
            "PBP",
            " P "
        )
        cardRecipe.setIngredient('P', Material.PAPER)
        cardRecipe.setIngredient('B', Material.BOOK)
        server.addRecipe(cardRecipe)

        val staffKey = NamespacedKey(this, "warden_heart_staff")
        val staffRecipe = ShapedRecipe(staffKey, WardenHeartStaff.createItem())
        staffRecipe.shape(
            "SNS",
            "SWS",
            "N N"
        )
        staffRecipe.setIngredient('W', RecipeChoice.ExactChoice(WardenHeart.createItem()))
        staffRecipe.setIngredient('N', Material.NETHERITE_BLOCK)
        staffRecipe.setIngredient('S', Material.SCULK)
        server.addRecipe(staffRecipe)

        val witherStaffKey = NamespacedKey(this, "wither_staff")
        val witherStaffRecipe = ShapedRecipe(witherStaffKey, WitherStaff.createItem())
        witherStaffRecipe.shape(
            " W ",
            "SBS",
            " S "
        )
        witherStaffRecipe.setIngredient('W', Material.WITHER_SKELETON_SKULL)
        witherStaffRecipe.setIngredient('S', Material.STICK)
        witherStaffRecipe.setIngredient('B', Material.BLAZE_ROD)
        server.addRecipe(witherStaffRecipe)

        val doomBladeRecipe = DoomBlade.createRecipe(this)
        server.addRecipe(doomBladeRecipe)

        val endOfDoomStaffRecipe = EndOfDoomStaff.createRecipe(this)
        server.addRecipe(endOfDoomStaffRecipe)

        val heartCrusherRecipe = HeartCrusher.createRecipe(this)
        server.addRecipe(heartCrusherRecipe)

        val witherSwordRecipe = WitherSword.createRecipe(this)
        server.addRecipe(witherSwordRecipe)

        ForgedNetherStar.registerRecipe(this)
        HermesBoots.registerRecipe(this)
        DragonChestplate.registerRecipe(this)
        MinerHelmet.registerRecipe(this)
        LonginusLance.registerRecipe(this)
        AltarManager.registerRecipe(this)

        server.pluginManager.registerEvents(EssenceListener(this), this)
        server.pluginManager.registerEvents(AltarGUI, this)

        PassiveTask().runTaskTimer(this, 60L, 60L)
        dragonEggTask = DragonEggShardTask()
        dragonEggTask!!.runTaskTimer(this, 1L, 1L)

        val voidOrbRecipe = ShapedRecipe(NamespacedKey(this, "void_orb"), createVoidOrbItem())
        voidOrbRecipe.shape(
            "SSS",
            "SNS",
            "SSS"
        )
        voidOrbRecipe.setIngredient('S', RecipeChoice.ExactChoice(createVoidShard()))
        voidOrbRecipe.setIngredient('N', Material.NETHERITE_SCRAP)
        server.addRecipe(voidOrbRecipe)

        logger.info("Essence plugin enabled.")
    }

    override fun onDisable() {
        AltarManager.cleanup()
        logger.info("Essence plugin disabled.")
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        if (command.name.lowercase() != "essence") return false
        if (!sender.hasPermission("essence.admin")) {
            sender.sendMessage(legacy("&cYou don't have permission to use this command."))
            return true
        }

        if (args.isEmpty() || args[0].lowercase() == "help") {
            sendHelp(sender)
            return true
        }

        when (args[0].lowercase()) {
            "reload" -> {
                ConfigManager.reload()
                Bukkit.getOnlinePlayers().forEach { EssenceType.refreshInventory(it) }
                sender.sendMessage(legacy("&aConfig reloaded."))
                return true
            }
            "hitbox" -> {
                val target = if (args.size >= 2) {
                    Bukkit.getPlayer(args[1])
                        ?: run { sender.sendMessage(legacy("&cPlayer not found: ${args[1]}")); return true }
                } else {
                    if (sender !is Player) { sender.sendMessage(legacy("&cConsole must specify a player.")); return true }
                    sender
                }
                if (target.uniqueId in hitboxPlayers) {
                    hitboxPlayers.remove(target.uniqueId)
                    target.sendMessage(legacy("&e히트박스 표시가 &c비활성화&e되었습니다."))
                } else {
                    hitboxPlayers.add(target.uniqueId)
                    target.sendMessage(legacy("&e히트박스 표시가 &a활성화&e되었습니다."))
                }
                return true
            }
            "altar" -> {
                if (sender !is Player) {
                    sender.sendMessage(legacy("&cThis command can only be used by a player."))
                    return true
                }
                val data = AltarManager.spawnAltar(sender.location)
                if (data != null) {
                    sender.sendMessage(legacy("&5보이드 제단이 설치되었습니다."))
                } else {
                    sender.sendMessage(legacy("&c제단을 설치할 수 없습니다."))
                }
                return true
            }
            "give" -> {
                if (args.size < 2) {
                    sender.sendMessage(legacy("&cUsage: /essence give <name> [player]"))
                    sender.sendMessage(legacy("&7종류: red, gold, blue, stimpack, lunaris, card, warden_heart, warden_heart_staff, wither_staff, end_of_doom, doom_blade, end_of_doom_staff, heart_crusher_sword, wither_sword, hermes_boots, dragon_chestplate, miner_helmet, longinus_lance"))
                    return true
                }
                val itemName = args[1].lowercase()
                val target: Player = if (args.size >= 3) {
                    Bukkit.getPlayer(args[2])
                        ?: run {
                            sender.sendMessage(legacy("&cPlayer not found: ${args[2]}"))
                            return true
                        }
                } else {
                    if (sender !is Player) {
                        sender.sendMessage(legacy("&cConsole must specify a player."))
                        return true
                    }
                    sender
                }

                when (itemName) {
                    "red" -> giveItem(target, EssenceType.RED)
                    "gold" -> giveItem(target, EssenceType.GOLD)
                    "blue" -> giveItem(target, EssenceType.BLUE)
                    "stimpack" -> giveItem(target, EssenceType.HEALTH_STIMPACK)
                    "red_corrupted" -> giveCorruptedEssence(target, EssenceType.RED)
                    "gold_corrupted" -> giveCorruptedEssence(target, EssenceType.GOLD)
                    "blue_corrupted" -> giveCorruptedEssence(target, EssenceType.BLUE)
                    "void_shard" -> giveVoidShard(target)
                    "void_orb" -> giveVoidOrb(target)
                    "lunaris" -> giveLunaris(target)
                    "card" -> giveCard(target)
                    "warden_heart" -> giveWardenHeart(target)
                    "warden_heart_staff" -> giveWardenHeartStaff(target)
                    "wither_staff" -> giveWitherStaff(target)
                    "end_of_doom" -> giveEndOfDoom(target)
                    "doom_blade" -> giveDoomBlade(target)
                    "end_of_doom_staff" -> giveEndOfDoomStaff(target)
                    "heart_crusher_sword" -> giveHeartCrusher(target)
                    "wither_sword" -> giveWitherSword(target)
                    "forged_nether_star" -> giveForgedNetherStar(target)
                    "hermes_boots" -> giveHermesBoots(target)
                    "dragon_chestplate" -> giveDragonChestplate(target)
                    "miner_helmet" -> giveMinerHelmet(target)
                    "longinus_lance" -> giveLonginusLance(target)
                    else -> {
                        sender.sendMessage(legacy("&cUnknown item: $itemName"))
                        sender.sendMessage(legacy("&7Available: red, gold, blue, stimpack, red_corrupted, gold_corrupted, blue_corrupted, void_shard, void_orb, lunaris, card, warden_heart, warden_heart_staff, wither_staff, end_of_doom, doom_blade, end_of_doom_staff, heart_crusher_sword, wither_sword, forged_nether_star, hermes_boots, dragon_chestplate, miner_helmet, longinus_lance"))
                        return true
                    }
                }

                if (sender !== target) {
                    sender.sendMessage(legacy("&aGave $itemName to ${target.name}"))
                }
                return true
            }
            else -> {
                sender.sendMessage(legacy("&cUnknown subcommand: ${args[0]}"))
                sender.sendMessage(legacy("&7Usage: /essence reload | /essence give <name> [player]"))
                return true
            }
        }
    }

    private fun sendHelp(sender: CommandSender) {
        sender.sendMessage(legacy("&6&l=== Essence Plugin 도움말 ==="))
        sender.sendMessage(legacy("&7에센스 플러그인 - 다양한 능력을 지닌 정수 아이템을 제공합니다."))
        sender.sendMessage(legacy(""))
        sender.sendMessage(legacy("&e/essence help              &7- 이 도움말 표시"))
        sender.sendMessage(legacy("&e/essence reload            &7- 설정 리로드"))
        sender.sendMessage(legacy("&e/essence give <type> [player] &7- 아이템 지급"))
        sender.sendMessage(legacy("&e/essence hitbox [player]   &7- 히트박스 표시 토글"))
        sender.sendMessage(legacy("&e/essence altar             &7- 보이드 제단 설치"))
        sender.sendMessage(legacy(""))

        for (type in EssenceType.entries) {
            sender.sendMessage(legacy("${type.prefixCode}${type.displayNameCode}"))
            // Passives
            val passives = type.effectivePassives()
            if (passives.isNotEmpty()) {
                val parts = passives.joinToString(", ") { eff ->
                    effectDisplay(eff.type, eff.amplifier)
                }
                sender.sendMessage(legacy("  &6&l패시브: &f$parts"))
            }
            // Penalties
            val penalties = type.effectivePenalties()
            if (penalties.isNotEmpty()) {
                val parts = penalties.joinToString(", ") { eff ->
                    effectDisplay(eff.type, eff.amplifier)
                }
                sender.sendMessage(legacy("  &c&l패널티: &f$parts"))
            }

            if (type == EssenceType.HEALTH_STIMPACK) {
                sender.sendMessage(legacy("  &a섭취 시간: &f${type.effectiveConsumeSeconds()}초"))
                val effects = type.effectiveSkillEffects()
                val parts = effects.joinToString(", ") { eff ->
                    "&f${effectDisplay(eff.type, eff.amplifier)}&7(${eff.duration / 20}초)"
                }
                sender.sendMessage(legacy("  &a효과: $parts"))
                sender.sendMessage(legacy("  &a쿨타임: &f${type.effectiveCooldown()}초"))
                continue
            }

            // Skill
            val skill = type.skill
            if (skill.isDash) {
                val cd = type.effectiveCooldown()
                val speed = type.effectiveDashSpeed()
                sender.sendMessage(legacy("  &6${skill.name} &7- 쿨타임 &e${cd}초&7, 속도 &e$speed"))
            } else {
                // Non-dash skill
                val effSkill = type.effectiveSkillEffects()
                val skillDur = type.effectiveSkillDuration()
                val skillCd = type.effectiveCooldown()
                val parts = effSkill.joinToString(", ") { eff ->
                    effectDisplay(eff.type, eff.amplifier)
                }
                sender.sendMessage(legacy("  &e${skill.name} &7- $parts"))
                sender.sendMessage(legacy("    &7지속 &e${skillDur}초&7, 쿨타임 &e${skillCd}초"))
            }
            sender.sendMessage(legacy(""))
        }

        // Lunaris weapon
        val lunarisCooldown = config.getDouble("weapons.lunaris.cooldown", 0.5)
        val lunarisRange = config.getDouble("weapons.lunaris.range", 8.0)
        val lunarisMinRange = config.getDouble("weapons.lunaris.min_range", 1.5)
        val lunarisConeAngle = config.getInt("weapons.lunaris.cone_angle", 120)
        val lunarisDamageMultiplier = ConfigManager.getLunarisDamageMultiplier()
        val lunarisDualCooldown = config.getDouble("weapons.lunaris.dual_cooldown", 2.0)
        val lunarisDualRange = config.getDouble("weapons.lunaris.dual_range", 7.0)
        val lunarisSlashCooldown = config.getDouble("weapons.lunaris.slash_cooldown", 3.0)
        val lunarisSlashRange = config.getDouble("weapons.lunaris.slash_range", 6.0)
        val lunarisGuardCooldown = config.getDouble("weapons.lunaris.guard_cooldown", 15.0)
        val lunarisGuardDuration = config.getInt("weapons.lunaris.guard_duration", 8)

        sender.sendMessage(legacy("&d&l[루나리스] &f"))
        sender.sendMessage(legacy("  &e검기 &7- 데미지 x&e${lunarisDamageMultiplier}&7, 사거리 &e${lunarisRange}m&7, 쿨타임 &e${lunarisCooldown}초"))
        sender.sendMessage(legacy("  &e달빛참 &7- 데미지 x&e${lunarisDamageMultiplier}&7, 180도 범위 &e${lunarisSlashRange}m&7, 쿨타임 &e${lunarisSlashCooldown}초"))
        sender.sendMessage(legacy("  &7[쌍검] &e문버스트 &7- 데미지 x&e${lunarisDamageMultiplier}&7, 원형 &e${lunarisDualRange}m&7, 쿨타임 &e${lunarisDualCooldown}초"))
        sender.sendMessage(legacy("  &7[쌍검] &e연속 참 &7- 2회 연속, 데미지 x&e${lunarisDamageMultiplier}&7, 사거리 &e${lunarisSlashRange}m&7, 쿨타임 &e${lunarisSlashCooldown}초"))
        sender.sendMessage(legacy("  &7[쉬프트] &e달빛수호 &7- 보호막, 지속 &e${lunarisGuardDuration}초&7, 쿨타임 &e${lunarisGuardCooldown}초"))

        // Card weapon
        val cardSingleCooldown = config.getDouble("weapons.card.single_card_cooldown", 0.3)
        val cardBarrageCooldown = config.getDouble("weapons.card.barrage_cooldown", 2.0)
        val cardBuffCooldown = config.getDouble("weapons.card.buff_cooldown", 12.0)
        val cardDamage = config.getDouble("weapons.card.card_damage", 4.0)
        val cardBuffDuration = config.getInt("weapons.card.buff_duration", 8)

        sender.sendMessage(legacy("&f&l[카드] &f"))
        sender.sendMessage(legacy("  &e좌클릭 - 카드 발사 &7- 데미지 &e${cardDamage}&7, 쿨타임 &e${cardSingleCooldown}초"))
        sender.sendMessage(legacy("  &e우클릭 - 카드 난사 &7- 5장 확산, 데미지 &e${cardDamage}&7, 쿨타임 &e${cardBarrageCooldown}초"))
        sender.sendMessage(legacy("  &e쉬프트+좌클릭 - 가속 &7- 신속 II, 쿨타임 50% 감소, 지속 &e${cardBuffDuration}초, 쿨타임 &e${cardBuffCooldown}초"))

        // Warden Heart
        val whCooldown = config.getDouble("weapons.warden_heart.cooldown", 6.0)
        val whRange = config.getDouble("weapons.warden_heart.range", 20.0)
        val whDamage = config.getDouble("weapons.warden_heart.damage", 20.0)

        sender.sendMessage(legacy("&5&l[워든의 심장] &f"))
        sender.sendMessage(legacy("  &e워든 빔 &7- 데미지 &e${whDamage}&7, 사거리 &e${whRange}m&7, 쿨타임 &e${whCooldown}초"))

        // Warden Heart Staff
        val whsBeamCooldown = config.getDouble("weapons.warden_heart_staff.beam_cooldown", 6.0)
        val whsRange = config.getDouble("weapons.warden_heart_staff.range", 25.0)
        val whsBeamDamage = config.getDouble("weapons.warden_heart_staff.beam_damage", 35.0)
        val whsBlessCooldown = config.getDouble("weapons.warden_heart_staff.bless_cooldown", 25.0)
        val whsBlessDuration = config.getInt("weapons.warden_heart_staff.bless_duration", 10)
        val whsBurstCooldown = config.getDouble("weapons.warden_heart_staff.burst_cooldown", 8.0)
        val whsBurstRadius = config.getDouble("weapons.warden_heart_staff.burst_radius", 5.0)
        val whsBurstDamage = config.getDouble("weapons.warden_heart_staff.burst_damage", 15.0)

        sender.sendMessage(legacy("&5&l[워든의 심장 스태프] &f"))
        sender.sendMessage(legacy("  &e소닉 버스트 &7- 광역 &e${whsBurstRadius}m&7, 데미지 &e${whsBurstDamage}&7, 쿨타임 &e${whsBurstCooldown}초"))
        sender.sendMessage(legacy("  &e워든 빔 &7- 데미지 &e${whsBeamDamage}&7, 사거리 &e${whsRange}m&7, 쿨타임 &e${whsBeamCooldown}초"))
        sender.sendMessage(legacy("  &e워든의 가호 &7- 7종 버프, 지속 &e${whsBlessDuration}초&7, 쿨타임 &e${whsBlessCooldown}초"))

        // Wither Staff
        val wsSkullCooldown = config.getDouble("weapons.wither_staff.skull_cooldown", 2.0)
        val wsSkullDamage = config.getDouble("weapons.wither_staff.skull_damage", 12.0)
        val wsSlowCooldown = config.getDouble("weapons.wither_staff.slow_cooldown", 15.0)
        val wsSlowRadius = config.getDouble("weapons.wither_staff.slow_radius", 8.0)
        val wsSummonCooldown = config.getDouble("weapons.wither_staff.summon_cooldown", 30.0)
        val wsShadowCooldown = config.getDouble("weapons.wither_staff.shadow_cooldown", 18.0)
        val wsShadowDamage = config.getDouble("weapons.wither_staff.shadow_damage", 6.0)

        sender.sendMessage(legacy("&8&l[위더 스태프] &f"))
        sender.sendMessage(legacy("  &e위더 스컬 &7- 데미지 &e${wsSkullDamage}&7, 쿨타임 &e${wsSkullCooldown}초"))
        sender.sendMessage(legacy("  &e어둠의 속박 &7- 구속 IV, 반경 &e${wsSlowRadius}m&7, 쿨타임 &e${wsSlowCooldown}초"))
        sender.sendMessage(legacy("  &7[쉬프트+좌] &e소환술 &7- 위더 스켈레톤, 쿨타임 &e${wsSummonCooldown}초"))
        sender.sendMessage(legacy("  &7[쉬프트+우] &e그림자 연발 &7- 유도 &e12발&7, 데미지 &e${wsShadowDamage}&7, 쿨타임 &e${wsShadowCooldown}초"))

        // End of Doom
        val eodCooldown = config.getDouble("weapons.end_of_doom.cooldown", 8.0)
        val eodRange = config.getDouble("weapons.end_of_doom.range", 25.0)
        val eodDamage = config.getDouble("weapons.end_of_doom.damage", 24.0)

        sender.sendMessage(legacy("&5&l[엔드의 멸망] &f"))
        sender.sendMessage(legacy("  &e드래곤 브레스 빔 &7- 데미지 &e${eodDamage}&7, 사거리 &e${eodRange}m&7, 쿨타임 &e${eodCooldown}초"))

        // Doom Blade
        val dbSlashCd = config.getDouble("weapons.doom_blade.slash_cooldown", 0.5)
        val dbSlashDmg = config.getDouble("weapons.doom_blade.slash_damage", 6.0)
        val dbChainCd = config.getDouble("weapons.doom_blade.chain_cooldown", 2.5)
        val dbChainDmg = config.getDouble("weapons.doom_blade.chain_damage", 10.0)
        val dbJumpCd = config.getDouble("weapons.doom_blade.jump_beam_cooldown", 15.0)
        val dbJumpDmg = config.getDouble("weapons.doom_blade.jump_beam_damage", 8.0)
        val dbPullCd = config.getDouble("weapons.doom_blade.pull_cooldown", 10.0)
        val dbPullDmg = config.getDouble("weapons.doom_blade.pull_damage", 6.0)
        val dbExeCd = config.getDouble("weapons.doom_blade.execute_cooldown", 35.0)
        val dbExeDmg = config.getDouble("weapons.doom_blade.execute_damage", 60.0)

        sender.sendMessage(legacy("&c&l[멸망의 검] &f"))
        sender.sendMessage(legacy("  &c좌클릭 &7멸참 &e- 데미지 &e${dbSlashDmg}&7, 20m 투사체, 쿨 &e${dbSlashCd}초"))
        sender.sendMessage(legacy("  &c우클릭 &7영섬 &e- 5m 내 대상 순차 tp, 데미지 &e${dbChainDmg}&7, 쿨 &e${dbChainCd}초"))
        sender.sendMessage(legacy("  &5쉬프트+좌클릭 &7멸광 &e- 상승 후 빔 난사, 데미지 &e${dbJumpDmg}&7, 쿨 &e${dbJumpCd}초"))
        sender.sendMessage(legacy("  &5쉬프트+우클릭 &7흡혼 &e- 바라본 대상 당김, 데미지 &e${dbPullDmg}&7, 쿨 &e${dbPullCd}초"))
        sender.sendMessage(legacy("  &dF키 &7단죄 &e- 데미지 &e${dbExeDmg}&7, 엄격 판정, 쿨 &e${dbExeCd}초"))

        // End of Doom Staff
        val edsBreathCd = config.getDouble("weapons.end_of_doom_staff.breath_cooldown", 1.5)
        val edsBreathDmg = config.getDouble("weapons.end_of_doom_staff.breath_damage", 12.0)
        val edsBreathRange = config.getDouble("weapons.end_of_doom_staff.breath_range", 15.0)
        val edsCurseCd = config.getDouble("weapons.end_of_doom_staff.curse_cooldown", 7.5)
        val edsEnhCd = config.getDouble("weapons.end_of_doom_staff.enhanced_cooldown", 12.5)
        val edsEnhDmg = config.getDouble("weapons.end_of_doom_staff.enhanced_damage", 28.0)
        val edsFlyCd = config.getDouble("weapons.end_of_doom_staff.flight_cooldown", 25.0)
        val edsUltCd = config.getDouble("weapons.end_of_doom_staff.ultimate_cooldown", 60.0)
        val edsUltDmg = config.getDouble("weapons.end_of_doom_staff.ultimate_damage", 55.0)

        sender.sendMessage(legacy("&5&l[엔더 드래곤의 지팡이] &f"))
        sender.sendMessage(legacy("  &c좌클릭 &7드래곤 브레스 &e- 데미지 &e${edsBreathDmg}&7, 사거리 &e${edsBreathRange}m&7, 쿨 &e${edsBreathCd}초"))
        sender.sendMessage(legacy("  &c우클릭 &7저주 &e- 6m 원형 위터+발광+구속 II &e5초&7, 쿨 &e${edsCurseCd}초"))
        sender.sendMessage(legacy("  &5쉬프트+좌클릭 &7강화 브레스 &e- 점프+강화빔, 데미지 &e${edsEnhDmg}&7, 쿨 &e${edsEnhCd}초"))
        sender.sendMessage(legacy("  &5쉬프트+우클릭 &7비행 &e- &e5초&7 비행, 쿨 &e${edsFlyCd}초"))
        sender.sendMessage(legacy("  &dF키 &7궁극기 &e- 멸망의 구체, 데미지 &e${edsUltDmg}&7, 쿨 &e${edsUltCd}초"))

        // Heart Crusher
        val hcSlashCd = config.getDouble("weapons.heart_crusher_sword.slash_cooldown", 1.0)
        val hcSlashDmg = config.getDouble("weapons.heart_crusher_sword.slash_damage", 8.0)
        val hcPulseCd = config.getDouble("weapons.heart_crusher_sword.pulse_cooldown", 5.0)
        val hcPulseDmg = config.getDouble("weapons.heart_crusher_sword.pulse_damage", 10.0)
        val hcRuptCd = config.getDouble("weapons.heart_crusher_sword.rupture_cooldown", 10.0)
        val hcRuptBase = config.getDouble("weapons.heart_crusher_sword.rupture_base_damage", 12.0)
        val hcArmorCd = config.getDouble("weapons.heart_crusher_sword.armor_cooldown", 18.0)
        val hcEchoCd = config.getDouble("weapons.heart_crusher_sword.echo_cooldown", 45.0)
        val hcEchoDmg = config.getDouble("weapons.heart_crusher_sword.echo_damage", 35.0)

        sender.sendMessage(legacy("&3&l[심장 파쇄자] &f"))
        sender.sendMessage(legacy("  &c좌클릭 &7음파 참 &e- 데미지 &e${hcSlashDmg}&7, 사거리 15m, 쿨 &e${hcSlashCd}초"))
        sender.sendMessage(legacy("  &c우클릭 &7심장 고동 &e- AOE 발광, 데미지 &e${hcPulseDmg}&7, 쿨 &e${hcPulseCd}초"))
        sender.sendMessage(legacy("  &5쉬프트+좌클릭 &7심장 파열 &e- 처형, 기본 &e${hcRuptBase}&7~최대30, 쿨 &e${hcRuptCd}초"))
        sender.sendMessage(legacy("  &5쉬프트+우클릭 &7울림의 갑옷 &e- 저항II+가시 6초, 쿨 &e${hcArmorCd}초"))
        sender.sendMessage(legacy("  &dF키 &7파쇄의 메아리 &e- 광역 콘, 데미지 &e${hcEchoDmg}&7, 쿨 &e${hcEchoCd}초"))

        // Wither Sword
        val wsSkullCd = config.getDouble("weapons.wither_sword.skull_cooldown", 3.0)
        val wsSkullDmg = config.getDouble("weapons.wither_sword.skull_damage", 12.0)
        val wsSliceCd = config.getDouble("weapons.wither_sword.soul_slice_cooldown", 0.5)
        val wsSliceDmg = config.getDouble("weapons.wither_sword.soul_slice_damage", 9.0)
        val wsRushCd = config.getDouble("weapons.wither_sword.dark_rush_cooldown", 6.0)
        val wsRushDmg = config.getDouble("weapons.wither_sword.dark_rush_damage", 10.0)
        val wsFuryCd = config.getDouble("weapons.wither_sword.fury_cooldown", 17.5)
        val wsFuryDur = config.getInt("weapons.wither_sword.fury_duration", 8)

        sender.sendMessage(legacy("&8&l[위더의 검] &f"))
        sender.sendMessage(legacy("  &c좌클릭 &7영혼 베기 &e- 180도, 데미지 &e${wsSliceDmg}&7, 위터+구속, 쿨 &e${wsSliceCd}초"))
        sender.sendMessage(legacy("  &c우클릭 &7위더 스컬 &e- 데미지 &e${wsSkullDmg}&7, 위터 I 3초, 쿨 &e${wsSkullCd}초"))
        sender.sendMessage(legacy("  &5쉬프트+좌클릭 &7어둠의 돌진 &e- 돌진, 데미지 &e${wsRushDmg}&7, 쿨 &e${wsRushCd}초"))
        sender.sendMessage(legacy("  &5쉬프트+우클릭 &7위더의 분노 &e- 힘 II+저항 II+속도 I &e${wsFuryDur}초&7, 오라 지속딜, 쿨 &e${wsFuryCd}초"))
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>,
    ): MutableList<String> {
        if (command.name.lowercase() != "essence") return mutableListOf()
        if (!sender.hasPermission("essence.admin")) return mutableListOf()
        return when (args.size) {
            1 -> mutableListOf("help", "reload", "give", "hitbox", "altar")
                .filter { it.startsWith(args[0].lowercase()) }
                .toMutableList()
            2 -> {
                if (args[0].lowercase() == "give") {
                    mutableListOf("red", "gold", "blue", "stimpack", "red_corrupted", "gold_corrupted", "blue_corrupted", "void_shard", "void_orb", "lunaris", "card", "warden_heart", "warden_heart_staff", "wither_staff", "end_of_doom", "doom_blade", "end_of_doom_staff", "heart_crusher_sword", "wither_sword", "forged_nether_star", "hermes_boots", "dragon_chestplate", "miner_helmet", "longinus_lance")
                        .filter { it.startsWith(args[1].lowercase()) }
                        .toMutableList()
                } else mutableListOf()
            }
            3 -> {
                if (args[0].lowercase() == "give") {
                    Bukkit.getOnlinePlayers().map { it.name }
                        .filter { it.startsWith(args[2], ignoreCase = true) }
                        .toMutableList()
                } else mutableListOf()
            }
            else -> mutableListOf()
        }
    }

    private fun giveItem(player: Player, type: EssenceType) {
        player.inventory.addItem(type.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("${type.prefixCode}&f아이템을 지급받았습니다."))
    }

    private fun giveCorruptedEssence(player: Player, baseType: EssenceType) {
        val base = baseType.createItem()
        val corrupted = Essence.createCorruptedItem(base)
        player.inventory.addItem(corrupted)
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&5&l[잠식된 ${baseType.displayNameCode}] &f아이템을 지급받았습니다."))
    }

    private fun giveLunaris(player: Player) {
        player.inventory.addItem(Lunaris.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&b&l[루나리스] &f아이템을 지급받았습니다."))
    }

    private fun giveCard(player: Player) {
        player.inventory.addItem(Card.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&f&l[카드] &f아이템을 지급받았습니다."))
    }

    private fun giveWardenHeart(player: Player) {
        player.inventory.addItem(WardenHeart.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&5&l[워든의 심장] &f아이템을 지급받았습니다."))
    }

    private fun giveWardenHeartStaff(player: Player) {
        player.inventory.addItem(WardenHeartStaff.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&5&l[워든의 심장 스태프] &f아이템을 지급받았습니다."))
    }

    private fun giveWitherStaff(player: Player) {
        player.inventory.addItem(WitherStaff.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&8&l[위더 스태프] &f아이템을 지급받았습니다."))
    }

    private fun giveEndOfDoom(player: Player) {
        player.inventory.addItem(EndOfDoom.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&5&l[엔드의 멸망] &f아이템을 지급받았습니다."))
    }

    private fun giveDoomBlade(player: Player) {
        player.inventory.addItem(DoomBlade.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&c&l[멸망의 검] &f아이템을 지급받았습니다."))
    }

    private fun giveEndOfDoomStaff(player: Player) {
        player.inventory.addItem(EndOfDoomStaff.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&5&l[엔더 드래곤의 지팡이] &f아이템을 지급받았습니다."))
    }

    private fun giveHeartCrusher(player: Player) {
        player.inventory.addItem(HeartCrusher.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&3&l[심장 파쇄자] &f아이템을 지급받았습니다."))
    }

    private fun giveForgedNetherStar(player: Player) {
        player.inventory.addItem(ForgedNetherStar.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&8&l[단조된 네더의 별] &f아이템을 지급받았습니다."))
    }

    private fun giveHermesBoots(player: Player) {
        player.inventory.addItem(HermesBoots.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&6&l[헤르메스의 부츠] &f아이템을 지급받았습니다."))
    }

    private fun giveDragonChestplate(player: Player) {
        player.inventory.addItem(DragonChestplate.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&5&l[용기사 갑옷] &f아이템을 지급받았습니다."))
    }

    private fun giveMinerHelmet(player: Player) {
        player.inventory.addItem(MinerHelmet.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&7&l[광부의 모자] &f아이템을 지급받았습니다."))
    }

    private fun giveLonginusLance(player: Player) {
        player.inventory.addItem(LonginusLance.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&6&l[롱기누스의 창] &f아이템을 지급받았습니다."))
    }

    private fun giveWitherSword(player: Player) {
        player.inventory.addItem(WitherSword.createItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&8&l[위더의 검] &f아이템을 지급받았습니다."))
    }

    private fun giveVoidShard(player: Player) {
        player.inventory.addItem(createVoidShard())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&8&l[공허의 파편] &f아이템을 지급받았습니다."))
    }

    private fun giveVoidOrb(player: Player) {
        player.inventory.addItem(createVoidOrbItem())
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f)
        player.sendMessage(legacy("&5&l[공허의 수정] &f아이템을 지급받았습니다."))
    }

    private fun effectDisplay(type: PotionEffectType, amplifier: Int): String {
        val level = amplifier + 1
        val roman = when (level) {
            1 -> "I"
            2 -> "II"
            3 -> "III"
            4 -> "IV"
            5 -> "V"
            6 -> "VI"
            7 -> "VII"
            8 -> "VIII"
            9 -> "IX"
            10 -> "X"
            else -> level.toString()
        }
        return "&f${type.name} &7${roman}"
    }

    companion object {
        lateinit var instance: Essence
            private set
        val hitboxPlayers = ConcurrentHashMap.newKeySet<UUID>()

        fun legacy(s: String): Component =
            LegacyComponentSerializer.legacyAmpersand().deserialize(s)

        fun actionBar(prefix: String, message: String): Component =
            legacy("$prefix&7 | &f$message")

        private val corruptedKey by lazy { NamespacedKey(instance, "corrupted") }

        private fun hasModelKey(item: ItemStack, key: String): Boolean {
            if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
            val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
            return data.strings().any { it == key }
        }

        fun createCorruptedItem(base: ItemStack): ItemStack {
            val essenceType = EssenceType.fromItem(base)
            if (essenceType == EssenceType.RED || essenceType == EssenceType.GOLD || essenceType == EssenceType.BLUE) {
                val corruptedType = when (essenceType) {
                    EssenceType.RED -> EssenceType.RED_CORRUPTED
                    EssenceType.GOLD -> EssenceType.GOLD_CORRUPTED
                    EssenceType.BLUE -> EssenceType.BLUE_CORRUPTED
                    else -> error("Unsupported essence type")
                }
                return corruptedType.createItem().also { result ->
                    result.amount = base.amount
                    base.enchantments.forEach { (enchantment, level) ->
                        result.addUnsafeEnchantment(enchantment, level)
                    }
                }
            }

            val result = base.clone()
            val corruptionLore: List<String> = when {
                hasModelKey(base, "red_crystal") -> listOf(
                    "",
                    "&d&l잠식된 능력",
                    " &f- &e낙하 피해 &b75% &e감소",
                    " &f- &e대쉬 쿨타임 &a3초",
                    " &f- &e좌클릭 시 &c후방 대쉬",
                )
                hasModelKey(base, "gold_crystal") -> listOf(
                    "",
                    "&d&l잠식된 능력",
                    " &f- &e저항 &bIII",
                    " &f- &e스킬에 즉시 치유 &bII&f 추가",
                    " &f- &e스킬 쿨타임 &e25초",
                )
                hasModelKey(base, "blue_crystal") -> listOf(
                    "",
                    "&d&l잠식된 능력",
                    " &f- &e허기가 &cI&f 로 감소",
                    " &f- &e스킬에 성급함 &bI&f + 돌고래의 가호 &bI",
                )
                hasModelKey(base, "lunaris") -> listOf(
                    "",
                    "&d&l잠식된 능력",
                    " &f- &e데미지 x&b2",
                    " &f- &e달빛 수호 저항 &bIII",
                    " &f- &e모든 쿨타임 &c+0.5초",
                )
                hasModelKey(base, "card") -> listOf(
                    "",
                    "&d&l잠식된 능력",
                    " &f- &e가속 사용 시 신속 &bIII&f + 쿨 75% 감소",
                    " &f- &e카드 난사 &b7발&f, 쿨 &e4초",
                )
                hasModelKey(base, "warden_heart") -> listOf(
                    "",
                    "&d&l잠식된 능력",
                    " &f- &e데미지 &b25",
                    " &f- &e사거리 &b25m",
                    " &f- &e쿨타임 &e5초",
                )
                hasModelKey(base, "end_of_doom") -> listOf(
                    "",
                    "&d&l잠식된 능력",
                    " &f- &e데미지 &b30",
                    " &f- &e사거리 &b30m",
                    " &f- &e쿨타임 &e6초",
                )
                hasModelKey(base, "forged_nether_star") -> listOf(
                    "",
                    "&d&l잠식된 능력",
                    " &f- &e충격파 데미지 &c+10",
                    " &f- &e쿨타임 &a-2초",
                )
                else -> emptyList()
            }

            result.editMeta { meta ->
                val current = meta.displayName()
                meta.displayName(legacy("&5잠식된 ").append(current ?: Component.empty()))
                if (corruptionLore.isNotEmpty()) {
                    val existingLore = meta.lore() ?: emptyList()
                    meta.lore(existingLore + corruptionLore.map { legacy(it) })
                }
                meta.persistentDataContainer.set(corruptedKey, PersistentDataType.BYTE, 1)
            }
            return EnchantEffect.makeEnchantable(result)
        }

        fun markCorrupted(item: ItemStack): ItemStack {
            item.editMeta { meta ->
                meta.persistentDataContainer.set(corruptedKey, PersistentDataType.BYTE, 1)
            }
            return item
        }

        fun isCorrupted(item: ItemStack): Boolean {
            if (!item.hasItemMeta()) return false
            return item.persistentDataContainer.has(corruptedKey, PersistentDataType.BYTE)
        }

        fun createVoidShard(): ItemStack {
            val item = ItemStack(Material.PAPER)
            item.editMeta { meta ->
                meta.displayName(legacy("&8공허의 파편"))
                meta.lore(listOf(legacy("&7공허의 힘이 깃든 파편")))
            }
            item.setData(
                DataComponentTypes.CUSTOM_MODEL_DATA,
                CustomModelData.customModelData().addString("void_shard").build(),
            )
            return EnchantEffect.makeEnchantable(item)
        }

        fun createVoidOrbItem(): ItemStack {
            val item = ItemStack(Material.PAPER)
            item.editMeta { meta ->
                meta.displayName(legacy("&5공허의 수정"))
                meta.lore(listOf(
                    legacy("&7공허의 힘이 깃든 수정"),
                    legacy("&7에센스 강화에 사용됩니다"),
                ))
                meta.setUnbreakable(true)
            }
            item.setData(
                DataComponentTypes.CUSTOM_MODEL_DATA,
                CustomModelData.customModelData().addString("void_orb").build(),
            )
            return EnchantEffect.makeEnchantable(item)
        }
    }
}
