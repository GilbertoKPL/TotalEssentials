package github.gilbertokpl.total.util

import github.gilbertokpl.total.TotalEssentials
import github.gilbertokpl.total.cache.data.PlayerData
import github.gilbertokpl.total.cache.data.ShopData
import github.gilbertokpl.total.config.files.LangConfig
import github.gilbertokpl.total.config.files.MainConfig
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.metadata.FixedMetadataValue
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.reflect.Field
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import github.gilbertokpl.total.cache.serializer.StoredLocation
import java.util.Locale.getDefault

object PlayerUtil {

    private const val MAX_PLAYTIME_MS = 94608000000L // 3 anos em milissegundos
    private const val API_ERROR = "Erro API"
    private const val IP_CACHE_MS = 6L * 60 * 60 * 1000 // 6 horas (ip-api free: 45 consultas/min)
    private val ipInfoCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<String>>>()

    var title: Boolean = true

    /** Presente no player so enquanto o teleporte do /home roda; outros plugins leem (ex.: planetas no TTC-Soled). */
    const val HOME_TELEPORT_MARK = "totalessentials:home"

    private val reflectionCache = ReflectionCache()

    /**
     * Teleporta um jogador de forma segura, usando teleportAsync se disponível
     */
    fun Player.teleportSafe(location: Location) {
        if (location.world == null && !loadDimension(location)) {
            sendMessage("§cO mundo desse destino não está disponível agora.")
            return
        }
        reflectionCache.teleportPlayer(this, location)
    }

    /** Carrega a dimensão de mod (DIM7, DIM-28...) de um destino salvo, se ela estiver descarregada. */
    private fun loadDimension(location: Location): Boolean {
        val name = (location as? StoredLocation)?.worldName ?: return false
        val id = Regex("^DIM(?:_[A-Z]+)?(-?\\d+)$").find(name)?.groupValues?.get(1)?.toIntOrNull() ?: return false
        try {
            Class.forName("net.minecraftforge.common.DimensionManager")
                .getMethod("initDimension", Integer.TYPE)
                .invoke(null, id)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return location.world != null
    }

    /**
     * Mandar TITLE todas versões
     */
    fun Player.title(t: String, subtitle: String) {
        if (!title) return
        try {
            this.sendTitle(t, subtitle)
        } catch (e: Exception) {
            title = false
        }

    }

    /**
     * Mandar SOUND todas versões
     */
    fun Player.sound(sound: String) {
        try {
            this.playSound(this.location, sound, 1f, 1f)
        } catch (e: Exception) {
            try {
                this.playSound(this.location, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f)
            }
            catch (e: Exception) {}
        }
    }

    /**
     * Envia mensagem para todos os jogadores online
     */
    fun sendAllSound(sound: String) {
        TotalEssentials.getCore().getReflection().getPlayers().forEach { player ->
            player.sound(sound)
        }
    }

    /**
     * Envia mensagem para todos os jogadores online
     */
    fun sendAllMessage(message: String) {
        TotalEssentials.getCore().getReflection().getPlayers().forEach { player ->
            player.sendMessage(message)
        }
    }

    /**
     * Envia mensagem para todos os jogadores online
     */
    fun sendAllAction(message: String) {
        TotalEssentials.getCore().getReflection().getPlayers().forEach { player ->
            reflectionCache.sendActionBar(player, message)
        }
    }

    /**
     * Envia mensagem para um jogador específico pelo nome
     */
    fun sendMessage(playerName: String, message: String) {
        val player = TotalEssentials.getInstance().server.getPlayerExact(playerName.lowercase())
        player?.sendMessage(message)
    }

    /**
     * Retorna a quantidade de jogadores online
     * @param includeVanished se deve incluir jogadores em vanish na contagem
     */
    fun getOnlinePlayersCount(includeVanished: Boolean = true): Int {
        val players = TotalEssentials.getCore().getReflection().getPlayers()

        if (includeVanished) {
            return players.size
        }

        return players.count { player ->
            PlayerData.vanishCache[player] != true
        }
    }

    private val playtimeLock = Any()

    /**
     * Salva o playtime de todos os jogadores online. Roda a cada minuto e no desligamento,
     * para uma queda do servidor nao apagar a sessao inteira de quem estava online.
     */
    fun savePlaytime() {
        if (!MainConfig.playtimeActivated) return

        val currentTime = System.currentTimeMillis()

        TotalEssentials.getCore().getReflection().getPlayers().forEach { player ->
            updatePlayerPlaytime(player, currentTime, false)
        }
    }

    /**
     * Fecha a sessao de quem saiu: soma o tempo e para de contar.
     */
    fun closePlaytime(player: Player) {
        updatePlayerPlaytime(player, System.currentTimeMillis(), true)
    }

    private fun updatePlayerPlaytime(player: Player, currentTime: Long, leaving: Boolean) = synchronized(playtimeLock) {
        // Sem inicio de sessao, o jogador ja saiu e o tempo dele ja foi somado.
        val sessionStart = PlayerData.playtimeLocal[player] ?: return
        val previousPlaytime = PlayerData.playTimeCache[player] ?: 0L

        val sessionDuration = currentTime - sessionStart
        var totalPlaytime = previousPlaytime + sessionDuration

        // Limita o playtime máximo
        if (totalPlaytime > MAX_PLAYTIME_MS) {
            totalPlaytime = MAX_PLAYTIME_MS
        }

        PlayerData.playTimeCache[player] = totalPlaytime
        if (leaving) PlayerData.playtimeLocal.remove(player) else PlayerData.playtimeLocal[player] = currentTime
    }

    /**
     * Converte GameMode para número (compatibilidade com versões antigas)
     */
    fun getGameModeAsNumber(gameMode: GameMode): Int {
        return when (gameMode) {
            GameMode.SURVIVAL -> 0
            GameMode.CREATIVE -> 1
            GameMode.ADVENTURE -> 2
            GameMode.SPECTATOR -> 3
            else -> 0 // Fallback para versões antigas
        }
    }

    /**
     * Converte número/string para GameMode
     */
    fun getGameModeFromString(input: String): GameMode {
        return when (input.lowercase()) {
            "0", "survival" -> GameMode.SURVIVAL
            "1", "creative" -> GameMode.CREATIVE
            "2", "adventure" -> safeGameMode(GameMode.ADVENTURE)
            "3", "spectator", "spectactor" -> safeGameMode(GameMode.SPECTATOR)
            else -> GameMode.SURVIVAL
        }
    }

    private fun safeGameMode(gameMode: GameMode): GameMode {
        return try {
            gameMode
        } catch (e: NoSuchFieldError) {
            GameMode.SURVIVAL
        }
    }

    /**
     * Verifica informações de IP usando ip-api.com
     * @return Lista com [País, Estado, Cidade, isVPN]
     */
    fun checkPlayerIP(ipAddress: String): List<String> {
        // address.toString() vem como "/177.1.2.3" (ou "/1.2.3.4:25565"): a API precisa so do IP
        val ip = normalizeIp(ipAddress)

        if (isLocalIp(ip)) {
            return listOf("Local", "Local", "Local", "false")
        }

        val cached = ipInfoCache[ip]
        if (cached != null && System.currentTimeMillis() - cached.first < IP_CACHE_MS) {
            return cached.second
        }

        return try {
            val info = fetchIPInfo(ip)
            // so guarda resultado valido: falha da API nao pode ficar presa no cache
            if (info[0] != API_ERROR) {
                ipInfoCache[ip] = Pair(System.currentTimeMillis(), info)
            }
            info
        } catch (e: Exception) {
            listOf(API_ERROR, API_ERROR, API_ERROR, "false")
        }
    }

    /**
     * Localizacao do IP para o registro/login (Discord). Usa o que o join ja buscou;
     * se ainda nao existe (jogador registrou antes da consulta terminar, ou anti-vpn desligado),
     * consulta agora. Chamar fora da thread principal.
     */
    fun locationFor(playerName: String, ipAddress: String): List<String> {
        val known = PlayerData.playerInfo[playerName]
        if (known != null && known.size >= 3 && known[0] != API_ERROR) {
            return known
        }
        return checkPlayerIP(ipAddress)
    }

    fun normalizeIp(raw: String): String {
        var ip = raw.trim().removePrefix("/")
        // IPv4 com porta
        if (ip.count { it == ':' } == 1) {
            ip = ip.substringBefore(':')
        }
        return ip.substringBefore('%') // escopo de IPv6
    }

    private fun isLocalIp(ip: String): Boolean {
        if (ip == "::1" || ip.startsWith("127.") || ip.startsWith("10.") || ip.startsWith("192.168.")) {
            return true
        }
        if (ip.startsWith("172.")) {
            val second = ip.split('.').getOrNull(1)?.toIntOrNull()
            return second != null && second in 16..31
        }
        return false
    }

    private fun fetchIPInfo(ipAddress: String): List<String> {
        val apiUrl = URL("http://ip-api.com/json/$ipAddress?fields=status,country,regionName,city,hosting&lang=pt-BR")

        val connection = apiUrl.openConnection()
        connection.connectTimeout = 4000
        connection.readTimeout = 4000

        connection.getInputStream().use { inputStream ->
            val jsonContent = BufferedReader(
                InputStreamReader(inputStream, StandardCharsets.UTF_8)
            ).use { it.readText() }

            return parseIPApiResponse(jsonContent)
        }
    }

    private fun parseIPApiResponse(json: String): List<String> {
        if (json.contains("\"status\":\"fail\"")) {
            return listOf(API_ERROR, API_ERROR, API_ERROR, "false")
        }

        val country = extractJsonValue(json, "country")
        val region = extractJsonValue(json, "regionName")
        val city = extractJsonValue(json, "city")
        val hosting = extractJsonBooleanValue(json, "hosting")

        // Sem prefixo: a mensagem do Discord ja traz "País:", "Estado:" e "Cidade:"
        return listOf(country, region, city, hosting)
    }

    private fun extractJsonBooleanValue(json: String, key: String): String {
        val pattern = "\"$key\":"
        val startIndex = json.indexOf(pattern)
        if (startIndex == -1) return "false"
        val valueStart = startIndex + pattern.length
        val remaining = json.substring(valueStart).trim()
        return if (remaining.startsWith("true")) "true" else "false"
    }

    private fun extractJsonValue(json: String, key: String): String {
        val startMarker = "\"$key\":\""
        val startIndex = json.indexOf(startMarker) + startMarker.length
        val endIndex = json.indexOf("\"", startIndex)

        return if (startIndex > startMarker.length && endIndex > startIndex) {
            json.substring(startIndex, endIndex)
        } else {
            "Unknown"
        }
    }

    /**
     * Teleporta jogador para uma loja
     */
    fun shopTeleport(player: Player, shopOwner: String) {
        val location = ShopData.shopLocation[shopOwner] ?: return

        teleportWithDelay(
            player = player,
            location = location,
            delaySeconds = MainConfig.homesTimeToTeleport,
            message = LangConfig.shopTeleport.replace("%player%", shopOwner),
            locationName = "shop"
        )
    }

    /**
     * Retorna URL do avatar do jogador
     */
    fun getMojangSkinURL(player: Player): String {
        return "https://minotar.net/avatar/${player.name.lowercase()}"
    }

    /**
     * Teleporta jogador com delay configurável
     */
    fun teleportWithDelay(
        player: Player,
        location: Location,
        delaySeconds: Int,
        message: String? = null,
        locationName: String
    ) = teleportWithMark(player, location, delaySeconds, message, locationName, null)

    /** Igual ao teleportWithDelay, com a marca [mark] no player enquanto o teleporte roda. */
    fun teleportWithMark(
        player: Player,
        location: Location,
        delaySeconds: Int,
        message: String?,
        locationName: String,
        mark: String?
    ) {
        // Bypass para jogadores com permissão ou delay 0
        if (player.hasPermission("totalessentials.bypass.teleport") || delaySeconds == 0) {
            teleportMarked(player, location, mark)
            message?.let { player.sendMessage(it) }
            return
        }

        // Verifica se já está em teleporte
        if (PlayerData.inTeleport[player] == true) {
            player.sendMessage(LangConfig.generalInTeleport)
            return
        }

        scheduleDelayedTeleport(player, location, delaySeconds, message, locationName, mark)
    }

    private fun teleportMarked(player: Player, location: Location, mark: String?) {
        if (mark == null) {
            player.teleportSafe(location)
            return
        }
        val plugin = TotalEssentials.getInstance()
        player.setMetadata(mark, FixedMetadataValue(plugin, true))
        try {
            player.teleportSafe(location)
        } finally {
            player.removeMetadata(mark, plugin)
        }
    }

    private fun scheduleDelayedTeleport(
        player: Player,
        location: Location,
        delaySeconds: Int,
        message: String?,
        locationName: String,
        mark: String?
    ) {
        PlayerData.inTeleport[player] = true

        val task = TotalEssentials.getCore().getTask()

        task.supplyLater(delaySeconds.toLong()) {
            PlayerData.inTeleport[player] = false

            task.sync {
                teleportMarked(player, location, mark)
                message?.let { player.sendMessage(it) }
            }
        }

        player.sendMessage(
            LangConfig.generalTimeToTeleport
                .replace("%local%", locationName)
                .replace("%time%", delaySeconds.toString())
        )
    }

    /**
     * Define o display name de um jogador (compatível com versões antigas)
     */
    fun setDisplayName(player: Player, displayName: String?) {
        reflectionCache.setPlayerDisplayName(player, displayName)
    }

    /**
     * Define o item na mão principal (compatível com versões antigas)
     */
    fun setItemInMainHand(player: Player, item: ItemStack?) {
        reflectionCache.setPlayerItemInHand(player, item)
    }

    /**
     * Cache de métodos de reflection para melhor performance
     */
    private class ReflectionCache {
        private val teleportAsyncMethod by lazy { findTeleportAsyncMethod() }
        private val actionBarSupport by lazy { findActionBarSupport() }
        private val legacyActionBarMethod by lazy { findLegacyActionBarMethod() }
        private var useLegacyDisplayName = false
        private var useLegacyItemInHand = false

        private val displayNameField by lazy {
            findField(Player::class.java, "displayName")
        }

        private val itemInHandField by lazy {
            findField(Player::class.java, "itemInHand")
        }

        fun teleportPlayer(player: Player, location: Location) {
            teleportAsyncMethod?.let { method ->
                try {
                    method.invoke(player, location)
                    return
                } catch (e: Exception) {
                    // Fallback para teleport normal
                }
            }

            player.teleport(location)
        }

        fun sendActionBar(player: Player, message: String) {
            if (actionBarSupport?.send(player, message) == true) return

            // Minecraft 1.5.2 has no native action bar. MCPCTotal provides this
            // optional adaptor; other legacy servers receive the text in chat.
            if (sendWithLegacyAdaptor(player, message)) return

            player.sendMessage(message)
        }

        fun setPlayerDisplayName(player: Player, displayName: String?) {
            if (!useLegacyDisplayName) {
                try {
                    player.setDisplayName(displayName)
                    return
                } catch (e: NoSuchMethodError) {
                    useLegacyDisplayName = true
                }
            }

            displayNameField?.set(player, displayName)
        }

        fun setPlayerItemInHand(player: Player, item: ItemStack?) {
            if (!useLegacyItemInHand) {
                try {
                    @Suppress("DEPRECATION")
                    player.setItemInHand(item)
                    return
                } catch (e: NoSuchMethodError) {
                    useLegacyItemInHand = true
                }
            }

            itemInHandField?.set(player, item)
        }

        private fun findTeleportAsyncMethod() = try {
            Player::class.java.getMethod("teleportAsync", Location::class.java)
        } catch (e: NoSuchMethodException) {
            null
        }

        private fun findActionBarSupport(): ActionBarSupport? {
            return try {
                val spigotMethod = Player::class.java.getMethod("spigot")
                val chatMessageType = Class.forName("net.md_5.bungee.api.ChatMessageType")
                val baseComponent = Class.forName("net.md_5.bungee.api.chat.BaseComponent")
                val textComponent = Class.forName("net.md_5.bungee.api.chat.TextComponent")
                val actionBar = chatMessageType.enumConstants.first { enumValue ->
                    (enumValue as Enum<*>).name == "ACTION_BAR"
                }
                val textConstructor = textComponent.getConstructor(String::class.java)
                val sendMethod = spigotMethod.returnType.methods.firstOrNull { method ->
                    method.name == "sendMessage" &&
                        method.parameterTypes.size == 2 &&
                        method.parameterTypes[0] == chatMessageType &&
                        (method.parameterTypes[1] == baseComponent ||
                            (method.parameterTypes[1].isArray &&
                                method.parameterTypes[1].componentType == baseComponent))
                } ?: return null

                ActionBarSupport(
                    spigotMethod,
                    sendMethod,
                    textConstructor,
                    actionBar,
                    baseComponent,
                    sendMethod.parameterTypes[1].isArray
                )
            } catch (e: ReflectiveOperationException) {
                null
            } catch (e: LinkageError) {
                null
            } catch (e: NoSuchElementException) {
                null
            }
        }

        private fun sendWithLegacyAdaptor(player: Player, message: String): Boolean {
            val smallTitle = legacyActionBarMethod ?: return false

            return try {
                smallTitle.invoke(null, player, message, 20, 100, 20)
                true
            } catch (e: ReflectiveOperationException) {
                false
            } catch (e: LinkageError) {
                false
            }
        }

        private fun findLegacyActionBarMethod(): java.lang.reflect.Method? {
            return try {
                Class.forName("gilbertokpl.mcpctotal.addons.ActionBarAdaptor").getMethod(
                    "smallTitle",
                    Player::class.java,
                    String::class.java,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType
                )
            } catch (e: ReflectiveOperationException) {
                null
            } catch (e: LinkageError) {
                null
            }
        }

        private class ActionBarSupport(
            private val spigotMethod: java.lang.reflect.Method,
            private val sendMethod: java.lang.reflect.Method,
            private val textConstructor: java.lang.reflect.Constructor<*>,
            private val actionBar: Any,
            private val baseComponent: Class<*>,
            private val usesComponentArray: Boolean
        ) {
            fun send(player: Player, message: String): Boolean {
                return try {
                    val spigot = spigotMethod.invoke(player)
                    val component = textConstructor.newInstance(message)
                    val payload = if (usesComponentArray) {
                        java.lang.reflect.Array.newInstance(baseComponent, 1).also { components ->
                            java.lang.reflect.Array.set(components, 0, component)
                        }
                    } else {
                        component
                    }

                    sendMethod.invoke(spigot, actionBar, payload)
                    true
                } catch (e: ReflectiveOperationException) {
                    false
                } catch (e: LinkageError) {
                    false
                }
            }
        }

        private fun findField(clazz: Class<*>, fieldName: String): Field? {
            return try {
                clazz.getDeclaredField(fieldName).apply { isAccessible = true }
            } catch (e: NoSuchFieldException) {
                null
            }
        }
    }
}
