package com.whitertc.daemon.routing

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

class LinuxRouteMonitor : RouteMonitor {
    private val logger = LoggerFactory.getLogger(LinuxRouteMonitor::class.java)
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val isRunning = AtomicBoolean(false)
    private var job: Job? = null
    private var process: Process? = null

    override fun start(onRouteChange: () -> Unit) {
        if (isRunning.getAndSet(true)) return
        job = scope.launch {
            try {
                val proc = ProcessBuilder("ip", "monitor", "route")
                    .redirectErrorStream(true)
                    .start()
                process = proc
                val reader = proc.inputStream.bufferedReader()
                var lastTriggerTime = 0L

                while (isActive && isRunning.get()) {
                    val line = reader.readLine() ?: break
                    val isDefaultRoute = (line.contains("default via") || line.contains("default dev") || line.contains("Deleted default")) &&
                        !line.contains("table 51820") &&
                        !line.contains("dev tun0")

                    if (isDefaultRoute) {
                        val now = System.currentTimeMillis()
                        if (now - lastTriggerTime > 400L) {
                            lastTriggerTime = now
                            logger.info("Kernel default route change detected: {}. Triggering tunnel reconnect...", line.trim())
                            runCatching {
                                ProcessBuilder("resolvectl", "flush-caches").start().waitFor()
                            }
                            onRouteChange()
                        }
                    }
                }
            } catch (e: Exception) {
                if (isActive && isRunning.get()) {
                    logger.warn("Linux route monitor error: {}", e.message)
                }
            } finally {
                runCatching { process?.destroyForcibly() }
            }
        }
    }

    override fun close() {
        if (isRunning.compareAndSet(true, false)) {
            job?.cancel()
            runCatching { process?.destroyForcibly() }
        }
    }
}
