package github.gilbertokpl.total.cache.serializer

import github.gilbertokpl.core.cache.interfaces.ICacheSerializer
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World

class LocationSerializer : ICacheSerializer<Location?, String> {
    override fun convertToDatabase(hash: Location?): String {
        return hash?.let {
            val worldName = (it as? StoredLocation)?.worldName ?: it.world?.name ?: "world"
            "${it.x};${it.y};${it.z};$worldName;${it.pitch};${it.yaw}"
        } ?: ""
    }

    override fun convertToCache(value: String): Location? {
        if (value.isEmpty()) return null

        return try {
            val parts = value.split(";")
            val x = parts.getOrElse(0) { "0.0" }.toDouble()
            val y = parts.getOrElse(1) { "0.0" }.toDouble()
            val z = parts.getOrElse(2) { "0.0" }.toDouble()
            val worldName = parts.getOrElse(3) { "world" }
            val pitch = parts.getOrElse(4) { "0.0" }.toFloat()
            val yaw = parts.getOrElse(5) { "0.0" }.toFloat()
            StoredLocation(worldName, x, y, z, yaw, pitch)
        } catch (e: Throwable) {
            e.printStackTrace()
            null
        }
    }
}

/**
 * Posicao salva. Guarda o nome do mundo, porque dimensao sem ninguem e descarregada: sem isso o
 * teleporte quebrava e a home era regravada no mundo principal.
 */
class StoredLocation(
    val worldName: String,
    x: Double,
    y: Double,
    z: Double,
    yaw: Float,
    pitch: Float
) : Location(Bukkit.getServer().getWorld(worldName), x, y, z, yaw, pitch) {
    override fun getWorld(): World? {
        val current = Bukkit.getServer().getWorld(worldName)
        setWorld(current)
        return current
    }
}
