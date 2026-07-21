package org.choice.essence.essence

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.Consumable
import io.papermc.paper.datacomponent.item.CustomModelData
import io.papermc.paper.datacomponent.item.FoodProperties
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.choice.essence.ConfigManager
import org.choice.essence.Essence
import org.choice.essence.weapon.EnchantEffect

data class PassiveDef(
    val type: PotionEffectType,
    val amplifier: Int,
    val durationSeconds: Int,
)

data class SkillDef(
    val name: String,
    val cooldownSeconds: Int,
    val isDash: Boolean = false,
    val dashSpeed: Double = 0.0,
    val effects: List<PotionEffect> = emptyList(),
    val consumable: Boolean = false,
    val consumeAmount: Int = 1,
    val sound: Sound = Sound.ENTITY_ENDER_DRAGON_FLAP,
)

enum class EssenceType(
    val modelDataKey: String,
    val prefixCode: String,
    val displayNameCode: String,
    val loreCodes: List<String>,
    val recipeKey: String,
    val recipeShape: List<String>,
    val recipeIngredients: Map<Char, Material>,
    val passives: List<PassiveDef>,
    val penalties: List<PassiveDef>,
    val skill: SkillDef,
    val skillParticle: Particle,
    val blockWithElytra: Boolean = false,
    val fallDamageReduction: Boolean = false,
    val fallDamageMultiplier: Double = 0.5,
    val hasRecipe: Boolean = true,
) {
    RED(
        modelDataKey = "red_crystal",
        prefixCode = "&c&l[붉은 정수] &f",
        displayNameCode = "&c붉은 정수",
        loreCodes = listOf(
            "&7민첩한 움직임을 선사하는 결정체",
            "",
            "&6&l패시브",
            " &f- &e이동 속도 증가 &7II",
            " &f- &e낙하 피해 &f50% &e감소",
            "",
            "&c&l패널티",
            " &f- &c겉날개 사용 시 대시 사용 불가",
            "",
            "&6&l스킬",
            " &f- &e우클릭 대쉬&7(5초 쿨타임)",
            " &7  쿨타임 &e5초",
            "",
            "&7빠른 전투의 결정체를 조심하세요"
        ),
        recipeKey = "red_essence",
        recipeShape = listOf("RBR", "RFR", "RBR"),
        recipeIngredients = mapOf(
            'R' to Material.REDSTONE,
            'B' to Material.BLAZE_ROD,
            'F' to Material.RABBIT_FOOT,
        ),
        passives = listOf(
            PassiveDef(PotionEffectType.SPEED, 1, 4),
        ),
        penalties = emptyList(),
        skill = SkillDef(
            name = "우클릭 대쉬",
            cooldownSeconds = 5,
            isDash = true,
            dashSpeed = 2.5,
        ),
        skillParticle = Particle.DUST_PLUME,
        blockWithElytra = true,
        fallDamageReduction = true,
    ),
    GOLD(
        modelDataKey = "gold_crystal",
        prefixCode = "&6&l[금빛 정수] &f",
        displayNameCode = "&6금빛 정수",
        loreCodes = listOf(
            "&7강력한 방어와 공격력을 지닌 수호의 결정",
            "",
            "&6&l패시브",
            " &f- &e저항 &bII",
            "",
            "&c&l패널티",
            " &f- &7구속 &fI",
            "",
            "&6&l스킬",
            " &f- &e우클릭 강화 방어",
            " &7  저항 &bV&f, 구속 &fI",
            " &7  지속 &e10초&7 쿨타임 &e20초",
            "",
            "&7누구에게나, 그 무엇으로도 막을 수 없는 강력함"
        ),
        recipeKey = "gold_essence",
        recipeShape = listOf("GGG", "GDG", "GGG"),
        recipeIngredients = mapOf(
            'G' to Material.GOLD_INGOT,
            'D' to Material.DIAMOND,
        ),
        passives = listOf(
            PassiveDef(PotionEffectType.RESISTANCE, 1, 5),
        ),
        penalties = listOf(
            PassiveDef(PotionEffectType.SLOWNESS, 0, 5),
        ),
        skill = SkillDef(
            name = "우클릭 강화 방어",
            cooldownSeconds = 20,
            effects = listOf(
                PotionEffect(PotionEffectType.RESISTANCE, 200, 4),
                PotionEffect(PotionEffectType.SLOWNESS, 200, 0),
            ),
            sound = Sound.BLOCK_ANVIL_LAND,
        ),
        skillParticle = Particle.GLOW,
    ),
    BLUE(
        modelDataKey = "blue_crystal",
        prefixCode = "&b&l[푸른 정수] &f",
        displayNameCode = "&b푸른 정수",
        loreCodes = listOf(
            "&7불과 물을 자유롭게 다스리는 하이브리드 정수",
            "",
            "&6&l패시브",
            " &f- &b내화 저항",
            " &f- &b수중 호흡",
            "",
            "&c&l패널티",
            " &f- &c허기 &bIII",
            "",
            "&6&l스킬",
            " &f- &b우클릭 신체 강화",
            " &7  신속 &bI&f, 힘 &bI&f, 저항 &bI",
            " &7  지속 &e15초&7 쿨타임 &e30초",
            "",
            "&7불과 물 속에서도 자유로울 수 있는 힘"
        ),
        recipeKey = "blue_essence",
        recipeShape = listOf("MBM", "BDB", "MBM"),
        recipeIngredients = mapOf(
            'M' to Material.MAGMA_CREAM,
            'B' to Material.LAPIS_LAZULI,
            'D' to Material.DIAMOND,
        ),
        passives = listOf(
            PassiveDef(PotionEffectType.FIRE_RESISTANCE, 0, 5),
            PassiveDef(PotionEffectType.WATER_BREATHING, 0, 5),
        ),
        penalties = listOf(
            PassiveDef(PotionEffectType.HUNGER, 2, 5),
        ),
        skill = SkillDef(
            name = "우클릭 신체 강화",
            cooldownSeconds = 30,
            effects = listOf(
                PotionEffect(PotionEffectType.SPEED, 300, 0),
                PotionEffect(PotionEffectType.STRENGTH, 300, 0),
                PotionEffect(PotionEffectType.RESISTANCE, 300, 0),
            ),
            sound = Sound.BLOCK_BEACON_ACTIVATE,
        ),
        skillParticle = Particle.ELECTRIC_SPARK,
    ),
    HEALTH_STIMPACK(
        modelDataKey = "health_stimpack",
        prefixCode = "&a&l[회복 스팀팩] &f",
        displayNameCode = "&a회복 스팀팩",
        loreCodes = listOf(
            "&7응급 처치용으로 만들어진 비상용 회복제",
            "",
            "&6&l스킬",
            " &f- &a우클릭하여 먹기",
            " &7  즉시 회복 &bI",
            " &7  배고픔 회복",
            " &7  재생 &bIV &7(6초)",
            " &7  쿨타임 &e없음",
            "",
            "&7위급한 순간에 목숨을 보장합니다"
        ),
        recipeKey = "health_stimpack",
        recipeShape = listOf("AAA", "AGA", "AAA"),
        recipeIngredients = mapOf(
            'A' to Material.APPLE,
            'G' to Material.GLASS_BOTTLE,
        ),
        passives = emptyList(),
        penalties = emptyList(),
        skill = SkillDef(
            name = "회복",
            cooldownSeconds = 0,
            effects = listOf(
                PotionEffect(PotionEffectType.INSTANT_HEALTH, 1, 0),   // Instant Health I (♥2)
                PotionEffect(PotionEffectType.SATURATION, 1, 1),       // 배고픔 회복
                PotionEffect(PotionEffectType.REGENERATION, 120, 3),   // Regen IV, 6초
            ),
            consumable = true,
            consumeAmount = 1,
            sound = Sound.ENTITY_BEE_STING,
        ),
        skillParticle = Particle.GLOW,
    ),
    RED_CORRUPTED(
        modelDataKey = "red_crystal",
        prefixCode = "&c&l[잠식된 붉은 정수] &f",
        displayNameCode = "&c잠식된 붉은 정수",
        loreCodes = listOf(
            "&7공허에 잠식되어 더욱 위험해진 결정체",
            "",
            "&6&l패시브",
            " &f- &e이동 속도 증가 &bIII",
            " &f- &e낙하 피해 &f75% &e감소",
            "",
            "&c&l패널티",
            " &f- &c겉날개 사용 시 대시 사용 불가",
            "",
            "&6&l스킬",
            " &f- &e우클릭 &7전방 대쉬",
            " &f- &e좌클릭 &7후방 대쉬",
            " &7  쿨타임 &e3초",
            "",
            "&5공허에 잠식된 붉은 정수"
        ),
        recipeKey = "red_essence_corrupted",
        recipeShape = emptyList(),
        recipeIngredients = emptyMap(),
        passives = listOf(
            PassiveDef(PotionEffectType.SPEED, 2, 4),
        ),
        penalties = emptyList(),
        skill = SkillDef(
            name = "우클릭 대쉬 (잠식)",
            cooldownSeconds = 3,
            isDash = true,
            dashSpeed = 3.5,
        ),
        skillParticle = Particle.DUST_PLUME,
        blockWithElytra = true,
        fallDamageReduction = true,
        fallDamageMultiplier = 0.25,
        hasRecipe = false,
    ),
    GOLD_CORRUPTED(
        modelDataKey = "gold_crystal",
        prefixCode = "&6&l[잠식된 금빛 정수] &f",
        displayNameCode = "&6잠식된 금빛 정수",
        loreCodes = listOf(
            "&7공허에 잠식되어 더욱 단단해진 결정",
            "",
            "&6&l패시브",
            " &f- &e저항 &bIII",
            "",
            "&6&l스킬",
            " &f- &e우클릭 잠식 방어",
            " &7  저항 &bV&f, 흡수 &bII&f, 즉시 치유 &bII",
            " &7  지속 &e15초&7 쿨타임 &e25초",
            "",
            "&5공허에 잠식된 금빛 정수"
        ),
        recipeKey = "gold_essence_corrupted",
        recipeShape = emptyList(),
        recipeIngredients = emptyMap(),
        passives = listOf(
            PassiveDef(PotionEffectType.RESISTANCE, 2, 5),
        ),
        penalties = emptyList(),
        skill = SkillDef(
            name = "우클릭 잠식 방어",
            cooldownSeconds = 25,
            effects = listOf(
                PotionEffect(PotionEffectType.RESISTANCE, 300, 4),
                PotionEffect(PotionEffectType.ABSORPTION, 300, 1),
                PotionEffect(PotionEffectType.INSTANT_HEALTH, 1, 1),
            ),
            sound = Sound.BLOCK_ANVIL_LAND,
        ),
        skillParticle = Particle.GLOW,
        hasRecipe = false,
    ),
    BLUE_CORRUPTED(
        modelDataKey = "blue_crystal",
        prefixCode = "&b&l[잠식된 푸른 정수] &f",
        displayNameCode = "&b잠식된 푸른 정수",
        loreCodes = listOf(
            "&7공허에 잠식되어 더욱 자유로워진 정수",
            "",
            "&6&l패시브",
            " &f- &b내화 저항",
            " &f- &b수중 호흡",
            "",
            "&c&l패널티",
            " &f- &c허기 &bI",
            "",
            "&6&l스킬",
            " &f- &b우클릭 잠식 강화",
            " &7  신속 &bII&f, 힘 &bII&f, 저항 &bII",
            " &7  성급함 &bI&f, 돌고래의 가호 &bI",
            " &7  지속 &e20초&7 쿨타임 &e20초",
            "",
            "&5공허에 잠식된 푸른 정수"
        ),
        recipeKey = "blue_essence_corrupted",
        recipeShape = emptyList(),
        recipeIngredients = emptyMap(),
        passives = listOf(
            PassiveDef(PotionEffectType.FIRE_RESISTANCE, 0, 5),
            PassiveDef(PotionEffectType.WATER_BREATHING, 0, 5),
        ),
        penalties = listOf(
            PassiveDef(PotionEffectType.HUNGER, 0, 5),
        ),
        skill = SkillDef(
            name = "우클릭 잠식 강화",
            cooldownSeconds = 20,
            effects = listOf(
                PotionEffect(PotionEffectType.SPEED, 400, 1),
                PotionEffect(PotionEffectType.STRENGTH, 400, 1),
                PotionEffect(PotionEffectType.RESISTANCE, 400, 1),
                PotionEffect(PotionEffectType.HASTE, 400, 0),
                PotionEffect(PotionEffectType.DOLPHINS_GRACE, 400, 0),
            ),
            sound = Sound.BLOCK_BEACON_ACTIVATE,
        ),
        skillParticle = Particle.ELECTRIC_SPARK,
        hasRecipe = false,
    );

    // --- Config-driven effective values ---

    fun effectiveCooldown(): Int = ConfigManager.getCooldown(this)
    fun effectiveDashSpeed(): Double = ConfigManager.getDashSpeed(this)
    fun effectiveSkillDuration(): Int = ConfigManager.getSkillDuration(this)
    fun effectiveConsumeSeconds(): Float = ConfigManager.getConsumeSeconds(this)

    fun effectiveSkillEffects(): List<PotionEffect> {
        val duration = if (this == EssenceType.HEALTH_STIMPACK) {
            // For stimpack, use each effect's own duration
            skill.effects.mapIndexed { i, effect ->
                val amp = ConfigManager.getSkillEffectAmplifier(this, i)
                PotionEffect(effect.type, effect.duration, amp)
            }
        } else {
            val seconds = effectiveSkillDuration()
            skill.effects.mapIndexed { i, effect ->
                val amp = ConfigManager.getSkillEffectAmplifier(this, i)
                val ticks = if (effect.duration <= 1) effect.duration else seconds * 20
                PotionEffect(effect.type, ticks, amp)
            }
        }
        return duration
    }

    fun effectivePassives(): List<PotionEffect> {
        return passives.mapIndexed { i, passive ->
            val amp = ConfigManager.getPassiveAmplifier(this, i)
            val dur = ConfigManager.getPassiveDuration(this, i)
            PotionEffect(passive.type, dur * 20, amp, true, false, true)
        }
    }

    fun effectivePenalties(): List<PotionEffect> {
        return penalties.mapIndexed { i, penalty ->
            val amp = ConfigManager.getPenaltyAmplifier(this, i)
            val dur = ConfigManager.getPenaltyDuration(this, i)
            PotionEffect(penalty.type, dur * 20, amp, true, false, true)
        }
    }

    fun effectiveParticlesEnabled(): Boolean = ConfigManager.getParticlesEnabled()

    fun createItem(): ItemStack {
        val item = ItemStack(Material.PAPER)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy(displayNameCode))
            meta.lore(loreCodes.map { Essence.legacy(it) })
            meta.setUnbreakable(true)
        }
        item.setData(
            DataComponentTypes.CUSTOM_MODEL_DATA,
            CustomModelData.customModelData().addString(modelDataKey).build(),
        )
        if (name.endsWith("_CORRUPTED")) {
            Essence.markCorrupted(item)
        }
        if (this == EssenceType.HEALTH_STIMPACK) {
            item.setData(
                DataComponentTypes.CONSUMABLE,
                Consumable.consumable()
                    .consumeSeconds(effectiveConsumeSeconds())
                    .animation(ItemUseAnimation.EAT)
                    .hasConsumeParticles(true)
                    .build()
            )
            item.setData(
                DataComponentTypes.FOOD,
                FoodProperties.food()
                    .nutrition(0)
                    .saturation(0f)
                    .canAlwaysEat(true)
                    .build()
            )
        }
        return EnchantEffect.makeEnchantable(item)
    }

    fun registerRecipe(plugin: JavaPlugin) {
        val key = NamespacedKey(plugin, recipeKey)
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape(*recipeShape.toTypedArray())
        recipeIngredients.forEach { (char, material) ->
            recipe.setIngredient(char, RecipeChoice.MaterialChoice(material))
        }
        plugin.server.addRecipe(recipe)
    }

    companion object {
        private val nonCorrupted = entries.filter { !it.name.endsWith("_CORRUPTED") }
        private val keyMap = nonCorrupted.associateBy { it.modelDataKey }

        fun fromItem(item: ItemStack?): EssenceType? {
            if (item == null || item.type != Material.PAPER) return null
            if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return null
            val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return null
            val key = data.strings().firstOrNull() ?: return null
            val base = keyMap[key] ?: return null
            if (Essence.isCorrupted(item)) {
                return when (base) {
                    RED -> RED_CORRUPTED
                    GOLD -> GOLD_CORRUPTED
                    BLUE -> BLUE_CORRUPTED
                    else -> base
                }
            }
            return base
        }

        fun fromPlayer(player: org.bukkit.entity.Player): EssenceType? {
            return fromItem(player.inventory.itemInMainHand)
        }

        fun refreshInventory(player: org.bukkit.entity.Player) {
            player.inventory.contents.forEachIndexed { slot, item ->
                val type = fromItem(item) ?: return@forEachIndexed
                val currentItem = item ?: return@forEachIndexed
                val refreshed = type.createItem().also { result ->
                    result.amount = currentItem.amount
                    currentItem.enchantments.forEach { (enchantment, level) ->
                        result.addUnsafeEnchantment(enchantment, level)
                    }
                }
                player.inventory.setItem(slot, refreshed)
            }
        }
    }
}
