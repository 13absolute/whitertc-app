package com.whitertc.daemon.routing

import java.util.Locale
import com.whitertc.core.tun.TunDevice

interface RouteMonitor : AutoCloseable {
    fun start(onRouteChange: () -> Unit)
}

object RouteMonitorFactory {
    fun create(tunDevice: TunDevice? = null): RouteMonitor {
        val os = System.getProperty("os.name", "").lowercase(Locale.ROOT)
        return when {
            os.contains("linux") -> LinuxRouteMonitor()
            os.contains("win") -> WindowsRouteMonitor(tunDevice)
            else -> NoOpRouteMonitor()
        }
    }
}

class NoOpRouteMonitor : RouteMonitor {
    override fun start(onRouteChange: () -> Unit) {}
    override fun close() {}
}
