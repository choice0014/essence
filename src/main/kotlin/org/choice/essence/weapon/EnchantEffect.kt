package org.choice.essence.weapon

import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

object EnchantEffect {

    fun damageMultiplier(item: ItemStack): Double {
        var mult = 1.0
        mult += item.getEnchantmentLevel(Enchantment.SHARPNESS) * 0.08
        mult += item.getEnchantmentLevel(Enchantment.POWER) * 0.08
        mult += item.getEnchantmentLevel(Enchantment.SWEEPING_EDGE) * 0.04
        mult += item.getEnchantmentLevel(Enchantment.SMITE) * 0.12
        mult += item.getEnchantmentLevel(Enchantment.BANE_OF_ARTHROPODS) * 0.12
        mult += item.getEnchantmentLevel(Enchantment.IMPALING) * 0.1
        return mult
    }

    fun knockbackBonus(item: ItemStack): Double {
        var kb = 0.0
        kb += item.getEnchantmentLevel(Enchantment.KNOCKBACK) * 0.4
        kb += item.getEnchantmentLevel(Enchantment.PUNCH) * 0.4
        return kb
    }

    fun fireTicks(item: ItemStack): Int {
        var ticks = 0
        ticks += item.getEnchantmentLevel(Enchantment.FIRE_ASPECT) * 40
        ticks += item.getEnchantmentLevel(Enchantment.FLAME) * 40
        return ticks
    }

    fun cooldownReduction(item: ItemStack): Double {
        var reduction = 0.0
        reduction += item.getEnchantmentLevel(Enchantment.EFFICIENCY) * 0.03
        reduction += item.getEnchantmentLevel(Enchantment.QUICK_CHARGE) * 0.05
        reduction += item.getEnchantmentLevel(Enchantment.UNBREAKING) * 0.02
        return reduction
    }

    fun applyFire(entity: LivingEntity, item: ItemStack) {
        val ticks = fireTicks(item)
        if (ticks > 0) entity.fireTicks = entity.fireTicks.coerceAtLeast(ticks)
    }

    fun damageWithEnchants(entity: LivingEntity, player: Player, item: ItemStack, baseDamage: Double) {
        val mult = damageMultiplier(item)
        entity.damage(baseDamage * mult, player)
        applyFire(entity, item)
    }

    fun addKnockback(velocity: Vector, item: ItemStack, direction: org.bukkit.util.Vector? = null, baseStrength: Double = 0.0): Vector {
        val bonus = knockbackBonus(item)
        if (bonus <= 0.0 && direction == null) return velocity
        val add = if (direction != null) direction.clone().multiply(baseStrength + bonus) else Vector(0.0, 0.0, 0.0)
        return velocity.add(add)
    }

    fun makeEnchantable(item: ItemStack): ItemStack {
        item.editMeta { meta ->
            if (!meta.hasEnchantable()) {
                meta.setEnchantable(10)
            }
        }
        return item
    }
}
