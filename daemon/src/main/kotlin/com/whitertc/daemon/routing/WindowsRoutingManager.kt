package com.whitertc.daemon.routing

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.IntByReference
import java.io.FileDescriptor
import java.net.InetAddress
import java.nio.channels.DatagramChannel
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import com.whitertc.core.transport.JvmNioUdpSocketChannel
import com.whitertc.core.transport.UdpSocketChannel
import org.slf4j.LoggerFactory

interface Ws2_32Library : Library {
    fun setsockopt(s: Long, level: Int, optname: Int, optval: Pointer, optlen: Int): Int

    companion object {
        val INSTANCE: Ws2_32Library by lazy { Native.load("ws2_32", Ws2_32Library::class.java) }
        const val IPPROTO_IP = 0
        const val IPPROTO_IPV6 = 41
        const val IP_UNICAST_IF = 31
        const val IPV6_UNICAST_IF = 31
    }
}

@Structure.FieldOrder(
    "dwForwardDest", "dwForwardMask", "dwForwardPolicy", "dwForwardNextHop",
    "dwForwardIfIndex", "dwForwardType", "dwForwardProto", "dwForwardAge",
    "dwForwardNextHopAS", "dwForwardMetric1", "dwForwardMetric2", "dwForwardMetric3",
    "dwForwardMetric4", "dwForwardMetric5"
)
class MIB_IPFORWARDROW : Structure() {
    @JvmField var dwForwardDest: Int = 0
    @JvmField var dwForwardMask: Int = 0
    @JvmField var dwForwardPolicy: Int = 0
    @JvmField var dwForwardNextHop: Int = 0
    @JvmField var dwForwardIfIndex: Int = 0
    @JvmField var dwForwardType: Int = 0
    @JvmField var dwForwardProto: Int = 0
    @JvmField var dwForwardAge: Int = 0
    @JvmField var dwForwardNextHopAS: Int = 0
    @JvmField var dwForwardMetric1: Int = 0
    @JvmField var dwForwardMetric2: Int = 0
    @JvmField var dwForwardMetric3: Int = 0
    @JvmField var dwForwardMetric4: Int = 0
    @JvmField var dwForwardMetric5: Int = 0
}

interface IphlpapiLibrary : Library {
    fun GetBestInterface(destAddr: Int, bestIfIndex: IntByReference): Int
    fun GetBestRoute(destAddr: Int, sourceAddr: Int, bestRoute: MIB_IPFORWARDROW): Int

    companion object {
        val INSTANCE: IphlpapiLibrary by lazy { Native.load("iphlpapi", IphlpapiLibrary::class.java) }
    }
}

class WindowsRoutingManager(
    private val adapterName: String = "WhiteRTC",
    private val gatewayIp: String = "10.8.0.1"
) {

    private val logger = LoggerFactory.getLogger(WindowsRoutingManager::class.java)
    private val cachedPhysicalIfIndex = AtomicInteger(0)
    private val cachedPhysicalGateway = AtomicReference<String?>(null)
    private var pinnedServerIp: String? = null
    private var pinnedGatewayIp: String? = null

    init {
        // Pre-resolve physical interface index and gateway before any tunnel routes are installed
        val ifIdx = resolvePhysicalInterfaceIndex()
        if (ifIdx > 0) {
            resolvePhysicalGateway(ifIdx)
        }
    }

    fun resolvePhysicalGateway(ifIndex: Int, sampleTargetIp: String = "8.8.8.8"): String? {
        val cached = cachedPhysicalGateway.get()
        if (!cached.isNullOrBlank()) return cached

        // 1. Try JNA GetBestRoute
        try {
            val addr = InetAddress.getByName(sampleTargetIp)
            val bytes = addr.address
            val ipInt = ((bytes[3].toInt() and 0xFF) shl 24) or
                    ((bytes[2].toInt() and 0xFF) shl 16) or
                    ((bytes[1].toInt() and 0xFF) shl 8) or
                    (bytes[0].toInt() and 0xFF)

            val row = MIB_IPFORWARDROW()
            val rc = IphlpapiLibrary.INSTANCE.GetBestRoute(ipInt, 0, row)
            if (rc == 0 && row.dwForwardNextHop != 0) {
                val nh = row.dwForwardNextHop
                val gw = "${nh and 0xFF}.${(nh shr 8) and 0xFF}.${(nh shr 16) and 0xFF}.${(nh ushr 24) and 0xFF}"
                if (gw != "0.0.0.0") {
                    cachedPhysicalGateway.set(gw)
                    logger.info("Discovered physical gateway via GetBestRoute: $gw for interface $ifIndex")
                    return gw
                }
            }
        } catch (e: Throwable) {
            logger.debug("GetBestRoute failed to resolve gateway: ${e.message}")
        }

        // 2. Fallback: Parse netsh interface ipv4 show addresses <ifIndex>
        try {
            val proc = ProcessBuilder("netsh", "interface", "ipv4", "show", "addresses", ifIndex.toString())
                .redirectErrorStream(true)
                .start()
            val text = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            val match = Regex("""(?:Gateway|шлюз)[^:]*:\s*([0-9]+\.[0-9]+\.[0-9]+\.[0-9]+)""", RegexOption.IGNORE_CASE)
                .find(text)
            val gw = match?.groupValues?.get(1)
            if (!gw.isNullOrBlank() && gw != "0.0.0.0") {
                cachedPhysicalGateway.set(gw)
                logger.info("Discovered physical gateway via netsh addresses: $gw for interface $ifIndex")
                return gw
            }
        } catch (e: Throwable) {
            logger.warn("Failed to resolve physical gateway via netsh: ${e.message}")
        }

        return null
    }

    fun resolvePhysicalInterfaceIndex(sampleTargetIp: String = "8.8.8.8"): Int {
        val cached = cachedPhysicalIfIndex.get()
        if (cached > 0) return cached

        return try {
            val addr = InetAddress.getByName(sampleTargetIp)
            val bytes = addr.address
            val ipInt = ((bytes[3].toInt() and 0xFF) shl 24) or
                    ((bytes[2].toInt() and 0xFF) shl 16) or
                    ((bytes[1].toInt() and 0xFF) shl 8) or
                    (bytes[0].toInt() and 0xFF)

            val ifIndexRef = IntByReference()
            val rc = IphlpapiLibrary.INSTANCE.GetBestInterface(ipInt, ifIndexRef)
            if (rc == 0 && ifIndexRef.value > 0) {
                val index = ifIndexRef.value
                cachedPhysicalIfIndex.set(index)
                logger.info("Discovered physical egress interface index: $index (for target $sampleTargetIp)")
                index
            } else {
                logger.warn("GetBestInterface returned error $rc. Will fall back to default routing.")
                0
            }
        } catch (e: Throwable) {
            logger.warn("Failed to resolve physical interface index: ${e.message}")
            0
        }
    }

    fun queryUnderlayRoute(): Pair<Int, String?>? {
        return try {
            val proc = ProcessBuilder("netsh", "interface", "ipv4", "show", "route")
                .redirectErrorStream(true)
                .start()
            val text = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            val match = Regex("""0\.0\.0\.0/0\s+(\d+)\s+([0-9]+\.[0-9]+\.[0-9]+\.[0-9]+)""").find(text)
            if (match != null) {
                val idx = match.groupValues[1].toIntOrNull() ?: 0
                val gw = match.groupValues[2]
                if (idx > 0 && gw != "0.0.0.0") {
                    Pair(idx, gw)
                } else null
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    fun checkAndHandleUnderlayChange(): Boolean {
        val serverIp = pinnedServerIp ?: return false
        val underlay = queryUnderlayRoute() ?: return false
        val newIfIndex = underlay.first
        val newGateway = underlay.second

        val oldIfIndex = cachedPhysicalIfIndex.get()
        val oldGateway = cachedPhysicalGateway.get()

        if (newIfIndex == oldIfIndex && newGateway == oldGateway) {
            return false
        }

        logger.info("Physical underlay route change detected: ifIndex $oldIfIndex -> $newIfIndex, gateway $oldGateway -> $newGateway")

        // Remove old bypass route
        if (oldIfIndex > 0) {
            if (!oldGateway.isNullOrBlank()) {
                runCommand("netsh", "interface", "ipv4", "delete", "route", "$serverIp/32", "interface=$oldIfIndex", "nexthop=$oldGateway", "store=active")
            }
            runCommand("netsh", "interface", "ipv4", "delete", "route", "$serverIp/32", "interface=$oldIfIndex", "store=active")
        }

        // Add new bypass route
        if (newIfIndex > 0) {
            if (!newGateway.isNullOrBlank() && newGateway != "0.0.0.0") {
                runCommand("netsh", "interface", "ipv4", "add", "route", "$serverIp/32", "interface=$newIfIndex", "nexthop=$newGateway", "metric=1", "store=active")
                pinnedGatewayIp = newGateway
            } else {
                runCommand("netsh", "interface", "ipv4", "add", "route", "$serverIp/32", "interface=$newIfIndex", "metric=1", "store=active")
            }
        }

        cachedPhysicalIfIndex.set(newIfIndex)
        cachedPhysicalGateway.set(newGateway)
        return true
    }

    fun bindSocketToPhysicalInterface(channel: UdpSocketChannel, isIpv6: Boolean = false) {
        val rawChannel = channel.unwrapped
        val datagramChannel = (rawChannel as? JvmNioUdpSocketChannel)?.channel ?: return
        val socketFd = extractSocketHandle(datagramChannel)
        if (socketFd <= 0L) {
            logger.warn("Could not extract Winsock SOCKET handle from channel $channel")
            return
        }

        val ifIndex = resolvePhysicalInterfaceIndex()
        if (ifIndex <= 0) {
            logger.warn("No physical interface index available to bind socket $socketFd")
            return
        }

        try {
            val optVal = Memory(4)
            val level: Int
            val optName = Ws2_32Library.IP_UNICAST_IF

            if (!isIpv6) {
                level = Ws2_32Library.IPPROTO_IP
                // Winsock Endianness Bug: IPv4 IP_UNICAST_IF MUST be in Network Byte Order (htonl)
                optVal.setInt(0, Integer.reverseBytes(ifIndex))
            } else {
                level = Ws2_32Library.IPPROTO_IPV6
                // IPv6 IPV6_UNICAST_IF uses Host Byte Order (Little-Endian)
                optVal.setInt(0, ifIndex)
            }

            val rc = Ws2_32Library.INSTANCE.setsockopt(socketFd, level, optName, optVal, 4)
            if (rc == 0) {
                logger.info("Successfully bound socket $socketFd to physical interface $ifIndex (isIpv6=$isIpv6)")
            } else {
                logger.warn("setsockopt UNICAST_IF failed with error code $rc for socket $socketFd")
            }
        } catch (e: Throwable) {
            logger.warn("Failed to bind socket to physical interface: ${e.message}")
        }
    }

    fun installSplitDefaultRoutes(remoteServerHost: String? = null) {
        val physicalIndex = resolvePhysicalInterfaceIndex()
        val physicalGateway = if (physicalIndex > 0) resolvePhysicalGateway(physicalIndex) else null

        if (physicalIndex > 0 && !remoteServerHost.isNullOrBlank()) {
            runCatching {
                val ip = InetAddress.getByName(remoteServerHost).hostAddress
                logger.info("Adding bypass host route for VPN server $ip/32 via physical interface $physicalIndex (gateway: $physicalGateway)...")
                if (!physicalGateway.isNullOrBlank() && physicalGateway != "0.0.0.0") {
                    runCommand("netsh", "interface", "ipv4", "add", "route", "$ip/32", "interface=$physicalIndex", "nexthop=$physicalGateway", "metric=1", "store=active")
                    pinnedGatewayIp = physicalGateway
                } else {
                    runCommand("netsh", "interface", "ipv4", "add", "route", "$ip/32", "interface=$physicalIndex", "metric=1", "store=active")
                }
                pinnedServerIp = ip
            }
        }

        logger.info("Installing split-default routes (0.0.0.0/1 and 128.0.0.0/1) via interface '$adapterName' nexthop $gatewayIp...")
        runCommand("netsh", "interface", "ipv4", "add", "route", "0.0.0.0/1", "interface=$adapterName", "nexthop=$gatewayIp", "metric=1", "store=active")
        runCommand("netsh", "interface", "ipv4", "add", "route", "128.0.0.0/1", "interface=$adapterName", "nexthop=$gatewayIp", "metric=1", "store=active")

        // IPv6 split-default (::/1 and 8000::/1)
        runCommand("netsh", "interface", "ipv6", "add", "route", "::/1", "interface=$adapterName", "metric=1", "store=active")
        runCommand("netsh", "interface", "ipv6", "add", "route", "8000::/1", "interface=$adapterName", "metric=1", "store=active")
    }

    fun removeSplitDefaultRoutes() {
        logger.info("Removing split-default routes for interface '$adapterName'...")
        runCommand("netsh", "interface", "ipv4", "delete", "route", "0.0.0.0/1", "interface=$adapterName", "store=active")
        runCommand("netsh", "interface", "ipv4", "delete", "route", "128.0.0.0/1", "interface=$adapterName", "store=active")
        runCommand("netsh", "interface", "ipv6", "delete", "route", "::/1", "interface=$adapterName", "store=active")
        runCommand("netsh", "interface", "ipv6", "delete", "route", "8000::/1", "interface=$adapterName", "store=active")

        pinnedServerIp?.let { ip ->
            val physicalIndex = cachedPhysicalIfIndex.get()
            if (physicalIndex > 0) {
                val gw = pinnedGatewayIp
                if (!gw.isNullOrBlank()) {
                    runCommand("netsh", "interface", "ipv4", "delete", "route", "$ip/32", "interface=$physicalIndex", "nexthop=$gw", "store=active")
                }
                runCommand("netsh", "interface", "ipv4", "delete", "route", "$ip/32", "interface=$physicalIndex", "store=active")
            }
            pinnedServerIp = null
            pinnedGatewayIp = null
        }
    }

    private fun extractSocketHandle(channel: DatagramChannel): Long {
        return try {
            val fdVal = runCatching {
                val f = channel.javaClass.getDeclaredField("fdVal")
                f.isAccessible = true
                f.getLong(channel)
            }.getOrNull()
            if (fdVal != null && fdVal > 0L) return fdVal

            val fdField = runCatching {
                val f = channel.javaClass.getDeclaredField("fd")
                f.isAccessible = true
                f.get(channel) as? FileDescriptor
            }.getOrNull() ?: runCatching {
                val socket = channel.socket()
                val f = socket.javaClass.getDeclaredField("fd")
                f.isAccessible = true
                f.get(socket) as? FileDescriptor
            }.getOrNull() ?: runCatching {
                val socket = channel.socket()
                val implF = socket.javaClass.getDeclaredField("impl")
                implF.isAccessible = true
                val impl = implF.get(socket)
                val f = impl.javaClass.getDeclaredField("fd")
                f.isAccessible = true
                f.get(impl) as? FileDescriptor
            }.getOrNull()

            if (fdField != null) {
                // On Windows JVM, FileDescriptor has private long handle (Windows HANDLE/SOCKET)
                val handleField = runCatching {
                    val f = FileDescriptor::class.java.getDeclaredField("handle")
                    f.isAccessible = true
                    f.getLong(fdField)
                }.getOrNull()
                if (handleField != null && handleField > 0L) return handleField

                val intFdField = runCatching {
                    val f = FileDescriptor::class.java.getDeclaredField("fd")
                    f.isAccessible = true
                    f.getInt(fdField).toLong()
                }.getOrNull()
                intFdField ?: -1L
            } else {
                -1L
            }
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun runCommand(vararg args: String) {
        try {
            val proc = ProcessBuilder(*args).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            if (code != 0) {
                logger.warn("Command '${args.joinToString(" ")}' exited with code $code: $out")
            }
        } catch (e: Throwable) {
            logger.warn("Failed to execute '${args.joinToString(" ")}': ${e.message}")
        }
    }
}
