package org.choice.essence

import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.Chunk
import org.bukkit.scheduler.BukkitRunnable
import java.util.concurrent.ConcurrentHashMap

class DragonEggShardTask : BukkitRunnable() {

    private val eggLocations = ConcurrentHashMap.newKeySet<Location>()
    private val pendingChunkScans = ArrayDeque<Chunk>()
    private var scanIndex = 0
    private var ticksUntilDropCheck = 1200

    fun track(loc: Location) {
        eggLocations.add(loc.toBlockLocation())
    }

    fun untrack(loc: Location) {
        eggLocations.remove(loc.toBlockLocation())
    }

    fun isTracked(loc: Location): Boolean = loc.toBlockLocation() in eggLocations

    fun scanChunk(chunk: Chunk) {
        pendingChunkScans.addLast(chunk)
    }

    override fun run() {
        scanLoadedChunks()

        if (--ticksUntilDropCheck > 0) return
        ticksUntilDropCheck = 1200

        val toRemove = mutableListOf<Location>()
        for (loc in eggLocations) {
            val block = loc.block
            if (block.type != Material.DRAGON_EGG) {
                toRemove.add(loc)
                continue
            }
            checkEgg(block)
        }
        eggLocations.removeAll(toRemove)
    }

    private fun scanLoadedChunks() {
        var scannedBlocks = 0
        while (scannedBlocks < BLOCKS_PER_TICK && pendingChunkScans.isNotEmpty()) {
            val chunk = pendingChunkScans.first()
            val world = chunk.world
            val height = world.maxHeight - world.minHeight
            val x = scanIndex and 15
            val z = (scanIndex shr 4) and 15
            val y = world.minHeight + (scanIndex shr 8)
            val block = chunk.getBlock(x, y, z)

            if (block.type == Material.DRAGON_EGG) track(block.location)

            scanIndex++
            scannedBlocks++
            if (scanIndex >= 16 * 16 * height) {
                pendingChunkScans.removeFirst()
                scanIndex = 0
            }
        }
    }

    private fun checkEgg(egg: Block) {
        val below = egg.getRelative(0, -1, 0)
        if (below.type != Material.CRYING_OBSIDIAN) {
            egg.world.spawnParticle(Particle.SMOKE, egg.location.add(0.5, 0.5, 0.5), 5, 0.3, 0.3, 0.3, 0.02)
            return
        }
        val pos = egg.location.add(0.5, 1.0, 0.5)
        egg.world.dropItemNaturally(pos, Essence.createVoidShard())
        egg.world.spawnParticle(Particle.DRAGON_BREATH, pos, 30, 0.5, 0.5, 0.5, 0.1)
        egg.world.spawnParticle(Particle.FLASH, pos, 1, 0.0, 0.0, 0.0, 0.0)
        egg.world.playSound(pos, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 1.5f)
    }

    private companion object {
        const val BLOCKS_PER_TICK = 512
    }
}
