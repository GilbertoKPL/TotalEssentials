package github.gilbertokpl.core.utils

import java.io.File
import java.lang.management.ManagementFactory

/**
 * Dados da maquina sem biblioteca nativa.
 *
 * No 1.7.10 e no 1.5.2 o servidor ja traz uma JNA antiga, que entra na frente da que o OSHI precisa.
 * Nesse caso o OSHI falha inteiro e o /e host le daqui.
 */
internal object HostReader {

    data class Cpu(val name: String, val physical: Int, val logical: Int, val clockNow: String, val clockMax: String)

    /** Total e disponivel, em bytes. */
    data class Memory(val total: Long, val available: Long)

    private const val UNKNOWN = "Unknown"

    fun cpu(): Cpu {
        val info = read("/proc/cpuinfo")
        if (info != null) {
            val limit = read("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")?.trim()?.toLongOrNull()
            return parseCpu(info, limit)
        }
        val cores = Runtime.getRuntime().availableProcessors()
        return Cpu(System.getenv("PROCESSOR_IDENTIFIER") ?: UNKNOWN, 0, cores, UNKNOWN, UNKNOWN)
    }

    fun memory(): Memory {
        read("/proc/meminfo")?.let { parseMemory(it) }?.let { return it }
        val os = system() ?: return Memory(0, 0)
        @Suppress("DEPRECATION")
        return Memory(os.totalPhysicalMemorySize, os.freePhysicalMemorySize)
    }

    /** Uso do processador entre 0 e 1. */
    fun cpuLoad(): Double {
        @Suppress("DEPRECATION")
        val load = system()?.systemCpuLoad ?: return 0.0
        return if (load.isNaN() || load < 0) 0.0 else load
    }

    fun parseCpu(text: String, maxKiloHertz: Long?): Cpu {
        val blocks = text.replace("\r", "").split("\n\n").map { block ->
            block.lines().filter { ':' in it }
                .associate { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
        }.filter { "processor" in it }

        val first = blocks.firstOrNull().orEmpty()
        val name = first["model name"]?.takeIf { it.isNotBlank() } ?: armName(first["CPU part"])
        val physical = blocks.mapNotNull { block ->
            block["core id"]?.let { core -> (block["physical id"] ?: "0") to core }
        }.toSet().size
        val clocks = blocks.mapNotNull { it["cpu MHz"]?.toDoubleOrNull()?.toLong() }
        val max = maxKiloHertz?.div(1_000) ?: clocks.maxOrNull()

        return Cpu(
            name,
            physical,
            blocks.size,
            clocks.firstOrNull()?.toString() ?: UNKNOWN,
            max?.toString() ?: UNKNOWN
        )
    }

    fun parseMemory(text: String): Memory? {
        val values = text.lines().filter { ':' in it }.associate { line ->
            line.substringBefore(':').trim() to
                    line.substringAfter(':').trim().substringBefore(' ').toLongOrNull()
        }
        val total = values["MemTotal"] ?: return null
        val available = values["MemAvailable"] ?: values["MemFree"] ?: return null
        return Memory(total * 1_024, available * 1_024)
    }

    fun armName(part: String?): String = when (part) {
        "0xd0c" -> "Neoverse-N1"
        "0xd49" -> "Neoverse-N2"
        else -> UNKNOWN
    }

    private fun system() =
        ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean

    private fun read(path: String): String? = try {
        File(path).takeIf { it.canRead() }?.readText()
    } catch (e: Exception) {
        null
    }
}
