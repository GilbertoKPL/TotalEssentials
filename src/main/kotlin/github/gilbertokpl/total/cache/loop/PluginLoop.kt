package github.gilbertokpl.total.cache.loop

import github.gilbertokpl.total.TotalEssentials
import github.gilbertokpl.total.cache.inventory.Playtime
import github.gilbertokpl.total.cache.inventory.Shop
import github.gilbertokpl.total.config.files.MainConfig
import github.gilbertokpl.total.economy.MoneyManager
import github.gilbertokpl.total.util.PlayerUtil

import java.util.concurrent.TimeUnit

object PluginLoop {

    fun start() {
        TotalEssentials.getCore().getTask().getInternalExecutor().scheduleWithFixedDelay({
            refreshMoney()
            setupShopInventory()
            setupPlaytimeInventory()
            setupDiscordLoop()
        }, 5, 5, TimeUnit.MINUTES)

        // O banco e gravado a cada 5 minutos; somando a sessao a cada minuto, uma queda perde poucos minutos de jogo.
        TotalEssentials.getCore().getTask().getInternalExecutor()
            .scheduleWithFixedDelay({ savePlaytime() }, 1, 1, TimeUnit.MINUTES)
    }

    private fun savePlaytime() {
        try {
            PlayerUtil.savePlaytime()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun refreshMoney() {
        if (MainConfig.moneyActivated) {
            try {
                MoneyManager.refreshTycoon()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun setupShopInventory() {
        if (MainConfig.shopActivated) {
            try {
                Shop.setup()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun setupPlaytimeInventory() {
        if (MainConfig.playtimeActivated) {
            try {
                Playtime.setup()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun setupDiscordLoop() {
        if (MainConfig.discordbotSendTopicUpdate) {
            try {
                DiscordLoop.start()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}