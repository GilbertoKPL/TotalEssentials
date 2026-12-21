package github.gilbertokpl.total.commands

import github.gilbertokpl.core.command.pattern.CommandPattern
import github.gilbertokpl.core.command.CommandManager
import github.gilbertokpl.core.command.type.CommandTargetType
import github.gilbertokpl.total.cache.data.PlayerData
import github.gilbertokpl.total.config.files.LangConfig
import github.gilbertokpl.total.config.files.MainConfig
import github.gilbertokpl.total.util.FancyChat
import github.gilbertokpl.total.util.PlayerUtil
import github.gilbertokpl.total.util.PlayerUtil.teleportSafe
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class CommandHome : CommandManager("home") {

    override fun commandPattern(): CommandPattern {
        return CommandPattern(
            aliases = listOf("h", "homes"),
            active = MainConfig.homesActivated,
            target = CommandTargetType.PLAYER,
            countdown = 0,
            permission = "totalessentials.commands.home",
            minimumSize = 0,
            maximumSize = 1,
            usage = listOf(
                "/home <homeName>",
                "totalessentials.commands.home.other_/home <playername>:<homeName>",
                "totalessentials.commands.home.other_/home <playername>:"
            )
        )
    }


    override fun funCommand(sender: CommandSender, label: String, args: Array<out String>): Boolean {

        val p = sender as Player

        if (!PlayerData.checkIfPlayerExists(p)) return false

        if (args.isEmpty()) {
            val homes = PlayerData.homeCache[p]!!.keys.toList()
            val sentFancyMessage = FancyChat.sendCommandList(
                p,
                LangConfig.homesList,
                "%list%",
                homes.map { home ->
                    FancyChat.Action("§e$home", "/home $home")
                }
            )
            if (!sentFancyMessage) {
                p.sendMessage(LangConfig.homesList.replace("%list%", homes.toString()))
            }
            return false
        }

        //admin
        if (args[0].contains(":") && p.hasPermission("totalessentials.commands.home.other")) {
            val split = args[0].split(":")

            val pName = split[0].lowercase()

            if (!PlayerData.checkIfPlayerExists(pName)) {
                p.sendMessage(LangConfig.generalPlayerNotExist)
                return false
            }

            val homes = PlayerData.homeCache[pName]!!

            if (split.size < 2) {
                val template = LangConfig.homesOtherList.replace("%player%", pName)
                val sentFancyMessage = FancyChat.sendCommandList(
                    p,
                    template,
                    "%list%",
                    homes.keys.map { home ->
                        FancyChat.Action("§e$home", "/home $pName:$home")
                    }
                )
                if (!sentFancyMessage) {
                    p.sendMessage(template.replace("%list%", homes.keys.toString()))
                }
                return false
            }

            val loc = homes[split[1]] ?: run {
                p.sendMessage(
                    LangConfig.homesOtherList.replace("%player%", pName)
                        .replace("%list%", homes.map { it.key }.toString())
                )
                return false
            }

            p.teleportSafe(loc)


            p.sendMessage(
                LangConfig.homesTeleportedOther.replace(
                    "%home%",
                    split[1].lowercase()
                )
                    .replace("%player%", split[0])
            )

            return false
        }

        val nameHome = args[0].lowercase()

        val homes = PlayerData.homeCache[sender]!!

        //check if home don't exist
        val loc = homes[nameHome] ?: run {
            p.sendMessage(LangConfig.homesNameDontExist)
            return false
        }

        PlayerUtil.teleportWithMark(
            p,
            loc,
            MainConfig.homesTimeToTeleport,
            LangConfig.homesTeleported.replace("%home%", nameHome),
            nameHome,
            PlayerUtil.HOME_TELEPORT_MARK
        )

        return false
    }
}
