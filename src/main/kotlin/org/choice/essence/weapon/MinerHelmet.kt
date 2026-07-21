package org.choice.essence.weapon

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.plugin.java.JavaPlugin
import org.choice.essence.Essence

object MinerHelmet {
    const val MODEL_KEY = "miner_helmet"

    fun createItem(): ItemStack {
        val item = ItemStack(Material.IRON_HELMET)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy("&7&l광부의 모자"))
            meta.lore(
                listOf(
                    Essence.legacy("&7어두운 곳을 밝히는 광부의 헬멧"),
                    Essence.legacy(""),
                    Essence.legacy("&6&l패시브"),
                    Essence.legacy(" &f- &e야간 투시"),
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

    fun hasHelmet(player: Player): Boolean {
        val helmet = player.inventory.helmet
        if (helmet.type != Material.IRON_HELMET) return false
        if (!helmet.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = helmet.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == MODEL_KEY }
    }

    fun registerRecipe(plugin: JavaPlugin) {
        val key = NamespacedKey(plugin, "miner_helmet")
        val recipe = ShapedRecipe(key, createItem())
        recipe.shape(
            "III",
            "IRI",
            " I "
        )
        recipe.setIngredient('I', Material.IRON_INGOT)
        recipe.setIngredient('R', Material.REDSTONE_TORCH)
        plugin.server.addRecipe(recipe)
    }
}
