package github.gilbertokpl.core.utils

import github.gilbertokpl.core.TotalCore
import oshi.SystemInfo
import oshi.hardware.CentralProcessor
import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import java.text.DecimalFormat

class HostUtil(lf: TotalCore) {
    /** Fica nulo quando o OSHI nao funciona neste servidor; ai quem responde e o HostReader. */
    @Volatile
    private var si: SystemInfo? = null

    private val corePlugin = lf

    private var oldTicks = LongArray(CentralProcessor.TickType.entries.size)

    private val format = DecimalFormat("0.00")

    private val percentageValue = 100

    private val gigaByteConverse = 1_073_741_824

    private val megaHertzConverse = 1_000_000

    private val ip = try {
        InetAddress.getLocalHost().hostAddress
    } catch (e: Throwable) {
        "Unknown"
    }

    private var cpuName = "Unknown"

    private var cpuCores = "Unknown"

    private val cpuServerCores = Runtime.getRuntime().availableProcessors()

    private var gpu = "Unknown"

    private val file = Files.getFileStore(File("/").toPath())

    private var diskName = "Unknown"

    private val diskMax = file.totalSpace / gigaByteConverse

    private var memMax = 0L

    private val memServerMax = Runtime.getRuntime().maxMemory() / gigaByteConverse

    private val osName = System.getProperty("os.name") ?: "Unknown"

    private val osVersion = System.getProperty("os.version") ?: "Unknown"

    data class HostInfo(
        val ipAddress: String,
        val osName: String,
        val osVersion: String,
        val cpuName: String,
        val cpuUsage: String,
        val cpuCores: String,
        val cpuAvailable: String,
        val cpuClockMin: String,
        val cpuClockMax: String,
        val memoryMax: String,
        val memoryAllUsage: String,
        val memoryServerMax: String,
        val memoryServerUsage: String,
        val gpuName: String,
        val diskName: String,
        val diskMax: String,
        val diskUsage: String,
    )

    fun start() {
        corePlugin.getTask().async {
            try {
                startOshi()
            } catch (e: Throwable) {
                startReader()
            }
        }
    }

    private fun startOshi() {
        val info = SystemInfo()
        val siProcessor = info.hardware.processor
        val name = siProcessor.processorIdentifier.name

        cpuName = if (name == "") HostReader.armName(siProcessor.processorIdentifier.model) else name

        cpuCores = "${siProcessor.physicalProcessorCount} / ${siProcessor.logicalProcessorCount}"

        gpu = try {
            info.hardware.graphicsCards[0].name
        } catch (e: Throwable) {
            "Unknown"
        }

        memMax = info.hardware.memory.total / gigaByteConverse

        diskName = try {
            info.hardware.diskStores[0].name
        } catch (e: Throwable) {
            "Unknown"
        }

        si = info
    }

    private fun startReader() {
        val cpu = HostReader.cpu()
        cpuName = cpu.name
        cpuCores = if (cpu.physical > 0) "${cpu.physical} / ${cpu.logical}" else cpu.logical.toString()
        memMax = HostReader.memory().total / gigaByteConverse
        diskName = file.name().ifBlank { "Unknown" }
        // a primeira leitura do uso so marca o ponto de partida
        HostReader.cpuLoad()
    }

    fun getHost(): HostInfo {
        val usedHD = diskMax - (file.usableSpace / gigaByteConverse)
        val memServerUsed =
            ((Runtime.getRuntime().freeMemory() - Runtime.getRuntime().totalMemory()) * -1) / gigaByteConverse

        val siHardware = si?.hardware
        val memAvailable: Long
        val cpuLoad: Double
        val cpuMinMHZ: String
        val cpuMaxMHZ: String

        if (siHardware != null) {
            val siProcessor = siHardware.processor
            memAvailable = siHardware.memory.available
            cpuLoad = cpuData(siProcessor)
            cpuMinMHZ = (try {
                siProcessor.currentFreq[0] / megaHertzConverse
            } catch (e: Throwable) {
                "Unknown"
            }).toString()
            cpuMaxMHZ = (siProcessor.maxFreq / megaHertzConverse).toString()
        } else {
            val cpu = HostReader.cpu()
            memAvailable = HostReader.memory().available
            cpuLoad = HostReader.cpuLoad()
            cpuMinMHZ = cpu.clockNow
            cpuMaxMHZ = cpu.clockMax
        }

        val memUsed = (memAvailable / gigaByteConverse - memMax) * -1
        val cpuUsage = format.format(floatArrayPercent(cpuLoad)[0])

        return HostInfo(
            ipAddress = ip,
            osName = osName,
            osVersion = osVersion,
            cpuName = cpuName,
            cpuCores = cpuCores,
            cpuUsage = cpuUsage,
            cpuAvailable = cpuServerCores.toString(),
            cpuClockMin = cpuMinMHZ,
            cpuClockMax = cpuMaxMHZ,
            memoryMax = memMax.toString(),
            memoryAllUsage = memUsed.toString(),
            memoryServerMax = memServerMax.toString(),
            memoryServerUsage = memServerUsed.toString(),
            gpuName = gpu,
            diskName = diskName,
            diskMax = diskMax.toString(),
            diskUsage = usedHD.toString()
        )
    }

    private fun floatArrayPercent(d: Double): FloatArray {
        val f = FloatArray(1)
        f[0] = (percentageValue * d).toFloat()
        return f
    }

    private fun cpuData(proc: CentralProcessor): Double {
        val d = proc.getSystemCpuLoadBetweenTicks(oldTicks)
        oldTicks = proc.systemCpuLoadTicks
        return d
    }
}