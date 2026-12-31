package github.gilbertokpl.total.listeners

import github.gilbertokpl.total.TotalEssentials
import github.gilbertokpl.total.config.files.MainConfig
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerBedEnterEvent
import org.bukkit.event.player.PlayerBedLeaveEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.concurrent.ConcurrentHashMap

/**
 * Antiglitch da cama (antibugs.block-bed). Ao acordar, o jogo poe o jogador num espaco livre colado na cama e,
 * se nao houver, dentro do bloco de cima dela, e dava para atravessar tetos e paredes. Em vez de proibir
 * deitar, guarda de onde o jogador deitou e o devolve para la.
 */
class PlayerBedEnter : Listener {

    companion object {
        /** Onde cada jogador estava ao deitar; sai daqui depois que ele volta para la. */
        private val origins = ConcurrentHashMap<String, Location>()

        /** Para o /back nao guardar a posicao da cama. */
        fun origin(player: Player): Location? = origins[player.name]
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerBedEnter(event: PlayerBedEnterEvent) {
        if (!MainConfig.antibugsBlockBed) return
        if (event.player.hasPermission("totalessentials.bypass.bed")) return

        origins[event.player.name] = event.player.location
    }

    @EventHandler
    fun onPlayerBedLeave(event: PlayerBedLeaveEvent) {
        val player = event.player
        if (!origins.containsKey(player.name)) return

        // No tick seguinte: o servidor ainda esta posicionando o jogador ao lado da cama.
        player.server.scheduler.scheduleSyncDelayedTask(TotalEssentials.getInstance(), Runnable { goBack(player) })
    }

    /** Sair deitado salvaria a posicao da cama; LOWEST para voltar antes dos outros ouvintes. */
    @EventHandler(priority = EventPriority.LOWEST)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        goBack(event.player)
    }

    /** Deitado da para digitar comandos, e um /sethome guardaria a posicao de dentro da cama. */
    @EventHandler(priority = EventPriority.LOWEST)
    fun onCommand(event: PlayerCommandPreprocessEvent) {
        val player = event.player
        if (!player.isSleeping || !origins.containsKey(player.name)) return

        player.sendMessage("\u00a7c[TTC] Levante da cama para usar comandos.")
        event.isCancelled = true
    }

    private fun goBack(player: Player) {
        val origin = origins[player.name] ?: return
        try {
            val now = player.location
            // Se saiu dali por outro meio (outro teleporte, outra dimensao), nao puxa de volta.
            if (now.world == origin.world && now.distanceSquared(origin) <= 100.0) {
                player.teleport(origin)
            }
        } finally {
            origins.remove(player.name)
        }
    }
}
