package org.choice.essence.altar

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.BlockFace
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemFrame
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.NamespacedKey
import org.choice.essence.Essence
import org.choice.essence.weapon.EnchantEffect
import org.choice.essence.weapon.ForgedNetherStar
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object AltarManager {

    private val altars = ConcurrentHashMap<Location, AltarData>()

    data class AltarData(
        val itemFrame: ItemFrame,
        val interaction: Interaction,
    )

    val altarItem: ItemStack
        get() {
            val item = ItemStack(Material.DIAMOND)
            item.editMeta { meta ->
                meta.displayName(Essence.legacy("&5&l보이드 제단"))
                meta.lore(
                    listOf(
                        Essence.legacy("&7공허의 힘이 깃든 제단"),
                        Essence.legacy("&7에센스를 강화하는 데 사용됩니다"),
                    )
                )
                meta.setUnbreakable(true)
            }
            item.setData(
                DataComponentTypes.CUSTOM_MODEL_DATA,
                CustomModelData.customModelData().addString("void_altar").build(),
            )
            return EnchantEffect.makeEnchantable(item)
        }

    fun registerRecipe(plugin: JavaPlugin) {
        val key = NamespacedKey(plugin, "void_altar")
        val recipe = ShapedRecipe(key, altarItem)
        recipe.shape(
            "OCO",
            "CFC",
            "OCO"
        )
        recipe.setIngredient('O', Material.CRYING_OBSIDIAN)
        recipe.setIngredient('C', Material.POPPED_CHORUS_FRUIT)
        recipe.setIngredient('F', RecipeChoice.ExactChoice(ForgedNetherStar.createItem()))
        plugin.server.addRecipe(recipe)
    }

    fun spawnAltar(location: Location): AltarData? {
        val world = location.world ?: return null
        val center = location.toBlockLocation().add(0.5, 0.0, 0.5)
        val locKey = center.toBlockLocation()

        if (altars.containsKey(locKey)) return null

        val frame = world.spawn(center, ItemFrame::class.java) { f ->
            f.setFacingDirection(BlockFace.UP, true)
            f.isVisible = false
            f.isFixed = true
            f.setItem(altarItem, false)
            f.setCustomNameVisible(false)
        }

        val interaction = world.spawn(center, Interaction::class.java) { i ->
            i.setInteractionWidth(0.9f)
            i.setInteractionHeight(0.9f)
            i.setCustomNameVisible(false)
        }

        val data = AltarData(frame, interaction)
        altars[locKey] = data
        return data
    }

    fun isAltarItem(item: ItemStack): Boolean {
        if (item.type != Material.DIAMOND) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == "void_altar" }
    }

    fun isAltar(interaction: Interaction): Boolean {
        val data = altars[interaction.location.toBlockLocation()] ?: return false
        if (!data.interaction.isValid) {
            altars[interaction.location.toBlockLocation()] = data.copy(interaction = interaction)
        }
        if (!data.itemFrame.isValid) {
            altars[interaction.location.toBlockLocation()] = data.copy(itemFrame = interaction.location.world
                .getNearbyEntities(interaction.location, 0.1, 0.1, 0.1)
                .filterIsInstance<ItemFrame>()
                .firstOrNull() ?: data.itemFrame)
        }
        return true
    }

    fun isAltar(itemFrame: ItemFrame): Boolean {
        val data = altars[itemFrame.location.toBlockLocation()] ?: return false
        return data.itemFrame.uniqueId == itemFrame.uniqueId
    }

    fun removeAltar(interaction: Interaction?): Boolean {
        return removeAltarAt(interaction?.location)
    }

    fun removeAltar(itemFrame: ItemFrame): Boolean = removeAltarAt(itemFrame.location)

    private fun removeAltarAt(location: Location?): Boolean {
        val locationKey = location?.toBlockLocation()
        if (locationKey != null) {
            val data = altars.remove(locationKey)
            if (data != null) {
                val dropLoc = data.interaction.location.add(0.5, 0.5, 0.5)
                data.interaction.world.dropItemNaturally(dropLoc, altarItem)
                if (data.interaction.isValid) data.interaction.remove()
                if (data.itemFrame.isValid) data.itemFrame.remove()
                return true
            }
        }
        return false
    }

    fun removeAltarByUuid(interactionUuid: UUID): Boolean {
        val entry = altars.entries.find { it.value.interaction.uniqueId == interactionUuid } ?: return false
        altars.remove(entry.key)
        val data = entry.value
        val dropLoc = data.interaction.location.add(0.5, 0.5, 0.5)
        data.interaction.world.dropItemNaturally(dropLoc, altarItem)
        if (data.interaction.isValid) data.interaction.remove()
        if (data.itemFrame.isValid) data.itemFrame.remove()
        return true
    }

    fun cleanup() {
        altars.values.forEach { data ->
            val dropLocation = when {
                data.interaction.isValid -> data.interaction.location.add(0.5, 0.5, 0.5)
                data.itemFrame.isValid -> data.itemFrame.location
                else -> null
            }
            if (dropLocation != null) {
                dropLocation.world.dropItemNaturally(dropLocation, altarItem)
            }
            if (data.interaction.isValid) data.interaction.remove()
            if (data.itemFrame.isValid) data.itemFrame.remove()
        }
        altars.clear()
    }
}
