package github.gilbertokpl.total.commands

import github.gilbertokpl.core.command.pattern.CommandPattern
import github.gilbertokpl.core.command.CommandManager
import github.gilbertokpl.core.command.type.CommandTargetType
import github.gilbertokpl.total.config.files.LangConfig
import github.gilbertokpl.total.config.files.MainConfig
import github.gilbertokpl.total.util.MobProtection
import github.gilbertokpl.total.util.WorldUtil
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player

class CommandClearEntities : CommandManager("clearentities") {

    override fun commandPattern(): CommandPattern {
        return CommandPattern(
            aliases = listOf("limparchao"),
            active = MainConfig.clearentitiesActivated,
            target = CommandTargetType.ALL,
            countdown = 0,
            permission = "totalessentials.commands.clearentities",
            minimumSize = 0,
            maximumSize = 3,
            usage = listOf(
                "/limparchao",
                "/limparchao proteger <add [mob] | remover <mob> | listar | ver>",
            )
        )
    }

    override fun funCommand(sender: CommandSender, label: String, args: Array<out String>): Boolean {

        if (args.isEmpty()) {
            WorldUtil.clearEntities()
            return false
        }

        if (!args[0].equals("proteger", ignoreCase = true) || args.size < 2) {
            sender.sendMessage(LangConfig.ClearprotectUsage)
            return false
        }

        when (args[1].lowercase()) {
            "add" -> add(sender, args.getOrNull(2))
            "remover" -> remove(sender, args.getOrNull(2))
            "listar" -> sender.sendMessage(
                LangConfig.ClearprotectList.replace("%list%", MobProtection.list().joinToString(", "))
            )
            "ver" -> info(sender)
            else -> sender.sendMessage(LangConfig.ClearprotectUsage)
        }

        return false
    }

    private fun add(sender: CommandSender, value: String?) {
        val key = value ?: nearest(sender)?.let { MobProtection.keyToStore(it) }
        if (key == null) {
            sender.sendMessage(if (sender is Player) LangConfig.ClearprotectNoMob else LangConfig.ClearprotectUsage)
            return
        }
        val message = if (MobProtection.add(key)) LangConfig.ClearprotectAdded else LangConfig.ClearprotectAlready
        sender.sendMessage(message.replace("%mob%", key))
    }

    private fun remove(sender: CommandSender, value: String?) {
        if (value == null) {
            sender.sendMessage(LangConfig.ClearprotectUsage)
            return
        }
        val message = if (MobProtection.remove(value)) LangConfig.ClearprotectRemoved else LangConfig.ClearprotectNotFound
        sender.sendMessage(message.replace("%mob%", value))
    }

    private fun info(sender: CommandSender) {
        val mob = nearest(sender)
        if (mob == null) {
            sender.sendMessage(LangConfig.ClearprotectNoMob)
            return
        }
        sender.sendMessage(
            LangConfig.ClearprotectInfo
                .replace("%mob%", MobProtection.keyToStore(mob))
                .replace("%keys%", MobProtection.keysOf(mob).joinToString(", "))
                .replace("%protected%", MobProtection.isProtected(mob).toString())
        )
    }

    // Mesmo criterio do /idmob: o ser vivo mais proximo do jogador, num raio de 5 blocos.
    private fun nearest(sender: CommandSender): Entity? {
        if (sender !is Player) return null
        return sender.getNearbyEntities(5.0, 5.0, 5.0)
            .filter { it is LivingEntity && it !is Player }
            .minByOrNull { it.location.distanceSquared(sender.location) }
    }
}
