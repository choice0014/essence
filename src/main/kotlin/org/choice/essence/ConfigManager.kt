package org.choice.essence

import org.bukkit.configuration.file.FileConfiguration

import org.choice.essence.essence.EssenceType

object ConfigManager {
    private val plugin get() = Essence.instance
    private val config get(): FileConfiguration = plugin.config

    fun reload() {
        plugin.reloadConfig()
    }

    fun getCooldown(type: EssenceType): Int {
        return getInt(
            "essences.${type.name.lowercase()}.cooldown",
            config.getInt("cooldowns.${type.name.lowercase()}", defaultCooldown(type))
        )
    }

    fun getDashSpeed(type: EssenceType): Double {
        val newPath = "essences.${type.name.lowercase()}.dash_speed"
        if (config.contains(newPath)) return config.getDouble(newPath)
        val oldPath = "${type.name.lowercase()}.dash_speed"
        if (config.contains(oldPath)) return config.getDouble(oldPath)
        return defaultDashSpeed(type)
    }

    fun getSkillDuration(type: EssenceType): Int {
        return getInt(
            "essences.${type.name.lowercase()}.skill_duration",
            config.getInt("${type.name.lowercase()}.skill_duration", defaultSkillDuration(type))
        )
    }

    fun getSkillEffectAmplifier(type: EssenceType, index: Int): Int {
        val list = config.getMapList("essences.${type.name.lowercase()}.skill_effects")
        return if (index < list.size) {
            (list[index]["amplifier"] as? Number)?.toInt() ?: 0
        } else 0
    }

    fun getPassiveAmplifier(type: EssenceType, index: Int): Int {
        return getEffectAmplifier("passives", type, index, defaultPassiveAmplifier(type, index))
    }

    fun getPassiveDuration(type: EssenceType, index: Int): Int {
        return getEffectDuration("passives", type, index, defaultPassiveDuration(type, index))
    }

    fun getPenaltyAmplifier(type: EssenceType, index: Int): Int {
        return getEffectAmplifier("penalties", type, index, defaultPenaltyAmplifier(type, index))
    }

    fun getPenaltyDuration(type: EssenceType, index: Int): Int {
        return getEffectDuration("penalties", type, index, defaultPenaltyDuration(type, index))
    }

    fun getConsumeSeconds(type: EssenceType): Float {
        return config.getDouble("essences.${type.name.lowercase()}.consume_seconds", 2.0).toFloat()
    }

    fun getParticlesEnabled(): Boolean {
        return config.getBoolean("particles", true)
    }

    fun getLunarisDamageMultiplier(): Double {
        return config.getDouble("weapons.lunaris.damage_multiplier", 1.75)
    }

    // ─── Helpers ───────────────────────────────────────────

    private fun getInt(path: String, fallback: Int): Int {
        val value = config.getInt(path, Int.MIN_VALUE)
        return if (value == Int.MIN_VALUE) fallback else value
    }

    private fun getEffectAmplifier(category: String, type: EssenceType, index: Int, fallback: Int): Int {
        val list = config.getMapList("essences.${type.name.lowercase()}.${category}")
        return if (index < list.size) {
            (list[index]["amplifier"] as? Number)?.toInt() ?: fallback
        } else fallback
    }

    private fun getEffectDuration(category: String, type: EssenceType, index: Int, fallback: Int): Int {
        val list = config.getMapList("essences.${type.name.lowercase()}.${category}")
        return if (index < list.size) {
            (list[index]["duration"] as? Number)?.toInt() ?: fallback
        } else fallback
    }

    // ─── Default values ───────────────────────────────────

    private fun defaultDashSpeed(type: EssenceType): Double = when (type) {
        EssenceType.RED -> 2.5
        EssenceType.RED_CORRUPTED -> 3.5
        else -> 0.0
    }

    private fun defaultCooldown(type: EssenceType): Int = when (type) {
        EssenceType.RED -> 5
        EssenceType.GOLD -> 20
        EssenceType.BLUE -> 30
        EssenceType.HEALTH_STIMPACK -> 0
        EssenceType.RED_CORRUPTED -> 3
        EssenceType.GOLD_CORRUPTED -> 15
        EssenceType.BLUE_CORRUPTED -> 20
    }

    private fun defaultSkillDuration(type: EssenceType): Int = when (type) {
        EssenceType.RED -> 0
        EssenceType.GOLD -> 10
        EssenceType.BLUE -> 15
        EssenceType.HEALTH_STIMPACK -> 6
        EssenceType.RED_CORRUPTED -> 0
        EssenceType.GOLD_CORRUPTED -> 15
        EssenceType.BLUE_CORRUPTED -> 20
    }

    private fun defaultPassiveAmplifier(type: EssenceType, index: Int): Int = when (type) {
        EssenceType.RED -> 1
        EssenceType.GOLD -> 1
        EssenceType.BLUE -> 0
        EssenceType.HEALTH_STIMPACK -> 0
        EssenceType.RED_CORRUPTED -> 2
        EssenceType.GOLD_CORRUPTED -> 2
        EssenceType.BLUE_CORRUPTED -> 0
    }

    private fun defaultPassiveDuration(type: EssenceType, index: Int): Int = when (type) {
        EssenceType.RED -> 4
        EssenceType.GOLD -> 5
        EssenceType.BLUE -> 5
        EssenceType.HEALTH_STIMPACK -> 0
        EssenceType.RED_CORRUPTED -> 4
        EssenceType.GOLD_CORRUPTED -> 5
        EssenceType.BLUE_CORRUPTED -> 5
    }

    private fun defaultPenaltyAmplifier(type: EssenceType, index: Int): Int = when (type) {
        EssenceType.RED -> 0
        EssenceType.GOLD -> 0
        EssenceType.BLUE -> 2
        EssenceType.HEALTH_STIMPACK -> 0
        EssenceType.RED_CORRUPTED -> 0
        EssenceType.GOLD_CORRUPTED -> 0
        EssenceType.BLUE_CORRUPTED -> 2
    }

    private fun defaultPenaltyDuration(type: EssenceType, index: Int): Int = when (type) {
        EssenceType.RED -> 0
        EssenceType.GOLD -> 5
        EssenceType.BLUE -> 5
        EssenceType.HEALTH_STIMPACK -> 0
        EssenceType.RED_CORRUPTED -> 0
        EssenceType.GOLD_CORRUPTED -> 5
        EssenceType.BLUE_CORRUPTED -> 5
    }

    private fun defaultConsumeSeconds(type: EssenceType): Float = when (type) {
        EssenceType.HEALTH_STIMPACK -> 2.0f
        else -> 0.0f
    }
}
