package org.choice.essence.altar

import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.choice.essence.Essence
import java.util.UUID

object AltarGUI : Listener {

    private data class CorruptionRecipe(
        val baseModelKey: String,
        val material: Material,
        val createResult: (ItemStack) -> ItemStack,
    )

    private val recipes = listOf(
        CorruptionRecipe("red_crystal", Material.RABBIT_FOOT) { Essence.createCorruptedItem(it) },
        CorruptionRecipe("gold_crystal", Material.GOLD_INGOT) { Essence.createCorruptedItem(it) },
        CorruptionRecipe("blue_crystal", Material.MAGMA_CREAM) { Essence.createCorruptedItem(it) },
        CorruptionRecipe("lunaris", Material.ENDER_EYE) { Essence.createCorruptedItem(it) },
        CorruptionRecipe("card", Material.FEATHER) { Essence.createCorruptedItem(it) },
        CorruptionRecipe("warden_heart", Material.ECHO_SHARD) { Essence.createCorruptedItem(it) },
        CorruptionRecipe("end_of_doom", Material.DRAGON_BREATH) { Essence.createCorruptedItem(it) },
        CorruptionRecipe("forged_nether_star", Material.WITHER_ROSE) { Essence.createCorruptedItem(it) },
    )

    private const val SLOT_ESSENCE = 10
    private const val SLOT_VOID_ORB = 12
    private const val SLOT_MATERIAL = 14
    private const val SLOT_RESULT = 16

    private const val LABEL_ESSENCE = 2
    private const val LABEL_VOID_ORB = 4
    private const val LABEL_MATERIAL = 6
    private const val LABEL_RESULT = 8

    private val openGuis = mutableSetOf<UUID>()

    private val inputSlots = setOf(SLOT_ESSENCE, SLOT_VOID_ORB, SLOT_MATERIAL, SLOT_RESULT)

    private val paneSlots = (0..26).filter { it !in inputSlots }

    private fun pane(color: Material, name: String, lore: List<String> = emptyList()): ItemStack {
        val item = ItemStack(color)
        item.editMeta { meta ->
            meta.displayName(Essence.legacy(name))
            if (lore.isNotEmpty()) meta.lore(lore.map { Essence.legacy(it) })
        }
        return item
    }

    fun open(player: Player) {
        openGuis.add(player.uniqueId)
        val inv = Bukkit.createInventory(null, 27, Essence.legacy("&5&l보이드 제단"))
        setup(inv)
        player.openInventory(inv)
    }

    private fun setup(inv: Inventory) {
        for (slot in paneSlots) {
            inv.setItem(slot, pane(Material.BLACK_STAINED_GLASS_PANE, " "))
        }
        inv.setItem(LABEL_ESSENCE, pane(
            Material.LIME_STAINED_GLASS_PANE,
            "&a⬇ 아이템",
            listOf("&7잠식시킬 아이템을 아래에 넣으세요")
        ))
        inv.setItem(LABEL_VOID_ORB, pane(
            Material.PURPLE_STAINED_GLASS_PANE,
            "&5⬇ 공허의 수정",
            listOf("&7공허의 수정을 아래에 넣으세요")
        ))
        inv.setItem(LABEL_MATERIAL, pane(
            Material.YELLOW_STAINED_GLASS_PANE,
            "&6⬇ 재료",
            listOf("&7재료를 아래에 넣으세요")
        ))
        inv.setItem(LABEL_RESULT, pane(
            Material.RED_STAINED_GLASS_PANE,
            "&c⬇ 결과",
            listOf("&7재료가 일치하면 결과가 표시됩니다")
        ))
    }

    fun isOpen(playerId: UUID): Boolean = playerId in openGuis

    private fun isVoidOrb(item: ItemStack?): Boolean {
        if (item == null || item.type != Material.PAPER) return false
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return false
        val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
        return data.strings().any { it == "void_orb" }
    }

    private fun getModelKey(item: ItemStack): String? {
        if (!item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA)) return null
        return item.getData(DataComponentTypes.CUSTOM_MODEL_DATA)?.strings()?.firstOrNull()
    }

    private fun calculateResult(inv: Inventory) {
        val baseItem = inv.getItem(SLOT_ESSENCE) ?: run { inv.setItem(SLOT_RESULT, null); return }
        if (baseItem.amount != 1) { inv.setItem(SLOT_RESULT, null); return }
        val modelKey = getModelKey(baseItem) ?: run { inv.setItem(SLOT_RESULT, null); return }
        val voidOrbItem = inv.getItem(SLOT_VOID_ORB)
        if (!isVoidOrb(voidOrbItem)) { inv.setItem(SLOT_RESULT, null); return }
        val materialItem = inv.getItem(SLOT_MATERIAL) ?: run { inv.setItem(SLOT_RESULT, null); return }

        val recipe = recipes.find { it.baseModelKey == modelKey && materialItem.type == it.material }
        if (recipe == null) { inv.setItem(SLOT_RESULT, null); return }

        val result = recipe.createResult(baseItem).also { it.amount = 1 }
        inv.setItem(SLOT_RESULT, result)
    }

    private fun consumeIngredients(inv: Inventory) {
        for (slot in listOf(SLOT_ESSENCE, SLOT_VOID_ORB, SLOT_MATERIAL)) {
            val item = inv.getItem(slot) ?: continue
            val newAmount = item.amount - 1
            if (newAmount > 0) {
                item.amount = newAmount
                inv.setItem(slot, item)
            } else {
                inv.setItem(slot, null)
            }
        }
    }

    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        if (!isOpen(player.uniqueId)) return

        val slot = event.rawSlot
        val inv = event.inventory

        if (slot >= inv.size) return

        if (slot == SLOT_RESULT) {
            event.isCancelled = true
            val result = inv.getItem(SLOT_RESULT) ?: return
            if (event.cursor.type != Material.AIR) return
            player.setItemOnCursor(result.clone())
            inv.setItem(SLOT_RESULT, null)
            consumeIngredients(inv)
            return
        }

        if (slot in listOf(SLOT_ESSENCE, SLOT_VOID_ORB, SLOT_MATERIAL)) {
            Bukkit.getScheduler().runTask(Essence.instance, Runnable {
                calculateResult(inv)
            })
            return
        }

        event.isCancelled = true
    }

    @EventHandler
    fun onInventoryDrag(event: InventoryDragEvent) {
        val player = event.whoClicked as? Player ?: return
        if (!isOpen(player.uniqueId)) return

        val inv = event.inventory
        val altarSlots = setOf(SLOT_ESSENCE, SLOT_VOID_ORB, SLOT_MATERIAL, SLOT_RESULT)
        val affectedAltarSlots = event.rawSlots.filter { it < inv.size && it in altarSlots }

        if (affectedAltarSlots.isEmpty()) {
            event.isCancelled = true
            return
        }
        if (affectedAltarSlots.any { it == SLOT_RESULT }) {
            event.isCancelled = true
            return
        }

        Bukkit.getScheduler().runTask(Essence.instance, Runnable {
            calculateResult(inv)
        })
    }

    @EventHandler
    fun onInventoryClose(event: InventoryCloseEvent) {
        val player = event.player as? Player ?: return
        val inv = event.inventory
        if (inv.size != 27) return
        if (!openGuis.remove(player.uniqueId)) return
        for (slot in listOf(SLOT_ESSENCE, SLOT_VOID_ORB, SLOT_MATERIAL, SLOT_RESULT)) {
            val item = inv.getItem(slot) ?: continue
            val leftover = player.inventory.addItem(item)
            if (leftover.isNotEmpty()) {
                player.world.dropItem(player.location, leftover.values.first())
            }
        }
    }
}
