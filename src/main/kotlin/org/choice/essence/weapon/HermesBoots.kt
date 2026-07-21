package org.choice.essence.weapon

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.plugin.java.JavaPlugin
import org.choice.essence.Essence

object HermesBoots {
    const val MODEL_KEY = "hermes_boots"

    fun createItem(): ItemStack {
        val item = ItemStack(Material.GOLDEN_BOOTS)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&6&l헤르메스의 부츠"))
            meta.lore(
                listOf(
                    Essence.legacy("&7신속한 이동을 돕는 마법의 부츠"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l패시브"),
                    Essence.legacy(" &f- &e신속 II"),
                    Essence.legacy(" &f- &e낙하 피해 25% 감소"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l특수 능력"),
                    Essence.legacy(" &f- &e2단 점프 (&7더블 점프 시 구름 + 황금 파티클)"),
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

    fun hasBoots(player: Player): Boolean {
        val boots = player.inventory.boots
        if (boots.type != Material.GOLDEN_BOOTS) return false
        if (!boots.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = boots.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun registerRecipe(plugin: JavaPlugin) {
        val key = NamespacedKey(plugin, "hermes_boots")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape(
            "F F",
            "FGF",
            "F F"
        )
        recipe.setIngredient('F', Material.FEATHER)
        recipe.setIngredient('G', Material.GOLDEN_BOOTS)
        plugin.server.addRecipe(recipe)
    }

    fun doubleJump(player: Player) {
        player.allowFlight = false
        player.isFlying = false
        val velocity = player.location.direction.normalize()
        velocity.y = 0.3.coerceAtLeast(velocity.y)
        velocity.multiply(1.2)
        velocity.y += 0.8
        player.velocity = velocity
        player.world.playSound(player.location, Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.5f)
        player.world.spawnParticle(Particle.CLOUD, player.location, 20, 0.5, 0.1, 0.5, 0.05)
        player.world.spawnParticle(Particle.DUST, player.location, 15, 0.5, 0.1, 0.5, 0.0,
            Particle.DustOptions(Color.fromRGB(255, 215, 0), 1.5f), true)
    }

    fun fallDamageMultiplier(boots: ItemStack): Double {
        val ffLv = boots.getEnchantmentLevel(Enchantment.FEATHER_FALLING)
        return (0.75 - ffLv * 0.1).coerceIn(0.1, 1.0)
    }
}
