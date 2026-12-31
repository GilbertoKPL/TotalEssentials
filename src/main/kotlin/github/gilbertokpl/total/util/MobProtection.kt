package github.gilbertokpl.total.util

import github.gilbertokpl.total.TotalEssentials
import github.gilbertokpl.total.config.files.MainConfig
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Entity
import java.io.File
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Mobs que a limpeza do chao (/limparchao e o timer) nunca remove.
 *
 * Vale a lista da config (clearentities-mobs-not-clear) mais os mobs adicionados pelo comando,
 * que ficam em mobs-protegidos.yml. Cada entrada pode ser o nome do tipo (WITHER), o ID numerico
 * que o /idmob mostra ou o nome da classe do mob (para mobs de mods, cujo tipo e desconhecido).
 */
object MobProtection {

    private val added = CopyOnWriteArraySet<String>()

    private fun file() = File(TotalEssentials.getInstance().dataFolder, "mobs-protegidos.yml")

    fun load() {
        added.clear()
        val f = file()
        if (!f.exists()) return
        YamlConfiguration.loadConfiguration(f).getStringList("mobs").forEach { normalize(it)?.let(added::add) }
    }

    private fun save() {
        val yaml = YamlConfiguration()
        yaml.set("mobs", added.sorted())
        yaml.save(file())
    }

    private fun normalize(raw: String?): String? {
        val value = raw?.trim() ?: return null
        return if (value.isEmpty()) null else value.lowercase(Locale.ROOT)
    }

    /** Todas as formas pelas quais o mob pode ser reconhecido (tipo, ID e classe). */
    fun keysOf(entity: Entity): List<String> {
        val keys = ArrayList<String>(4)
        val type = entity.type
        if (type.name != "UNKNOWN") {
            keys.add(type.name.lowercase(Locale.ROOT))
            @Suppress("DEPRECATION")
            val id = type.typeId.toInt()
            if (id > 0) keys.add(id.toString())
        }
        handleClassName(entity)?.let {
            keys.add(it.lowercase(Locale.ROOT))
            keys.add(it.substringAfterLast('.').lowercase(Locale.ROOT))
        }
        return keys
    }

    /** Valor que o comando grava: o mais especifico que identifica este mob. */
    fun keyToStore(entity: Entity): String {
        val type = entity.type
        if (type.name != "UNKNOWN") return type.name
        return handleClassName(entity) ?: entity.javaClass.name
    }

    private fun handleClassName(entity: Entity): String? {
        return try {
            entity.javaClass.getMethod("getHandle").invoke(entity)?.javaClass?.name
        } catch (_: Throwable) {
            null
        }
    }

    fun isProtected(entity: Entity): Boolean {
        val configured = MainConfig.clearentitiesMobsNotClear.mapNotNull(::normalize)
        return keysOf(entity).any { it in added || it in configured }
    }

    fun add(value: String): Boolean {
        val key = normalize(value) ?: return false
        if (!added.add(key)) return false
        save()
        return true
    }

    fun remove(value: String): Boolean {
        val key = normalize(value) ?: return false
        if (!added.remove(key)) return false
        save()
        return true
    }

    fun list(): List<String> {
        return (MainConfig.clearentitiesMobsNotClear.mapNotNull(::normalize) + added).distinct().sorted()
    }

    fun addedList(): List<String> = added.sorted()
}
