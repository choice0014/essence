package org.choice.essence.weapon

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.plugin.java.JavaPlugin
import org.choice.essence.Essence

object DragonChestplate {
    const val MODEL_KEY = "dragon_chestplate"

    fun createItem(): ItemStack {
        val item = ItemStack(Material.NETHERITE_CHESTPLATE)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&5&l용기사 갑옷"))
            meta.lore(
                listOf(
                    Essence.legacy("&7용의 기운이 깃든 갑옷"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l패시브"),
                    Essence.legacy(" &f- &e저항 I"),
                    Essence.legacy(" &f- &e공격 받은 피해의 25% 반사"),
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

    fun hasChestplate(player: Player): Boolean {
        val chest = player.inventory.chestplate
        if (chest.type != Material.NETHERITE_CHESTPLATE) return false
        if (!chest.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = chest.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun reflectDamage(player: Player, attacker: LivingEntity, damage: Double) {
        val reflectDmg = damage * 0.25
        attacker.damage(reflectDmg, player)
        attacker.world.spawnParticle(Particle.DUST, attacker.location.add(0.0, 1.0, 0.0), 20, 0.5, 0.5, 0.5, 0.0,
            Particle.DustOptions(Color.fromRGB(150, 0, 255), 2.0f), true)
        attacker.world.spawnParticle(Particle.DRAGON_BREATH, attacker.location.add(0.0, 1.0, 0.0), 10, 0.3, 0.3, 0.3, 0.05)
        attacker.world.playSound(attacker.location, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 1.0f, 1.5f)
    }

    fun registerRecipe(plugin: JavaPlugin) {
        val key = NamespacedKey(plugin, "dragon_chestplate")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape(
            "P P",
            "PCP",
            "PPP"
        )
        recipe.setIngredient('P', Material.PURPUR_BLOCK)
        recipe.setIngredient('C', Material.NETHERITE_CHESTPLATE)
        plugin.server.addRecipe(recipe)
    }
}
