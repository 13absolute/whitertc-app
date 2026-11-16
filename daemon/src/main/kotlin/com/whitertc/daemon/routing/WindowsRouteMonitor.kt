package com.whitertc.daemon.routing

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.ptr.PointerByReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import com.whitertc.core.tun.TunDevice
import com.whitertc.daemon.tun.WindowsTunDevice
import org.slf4j.LoggerFactory

interface WindowsRouteMonitorIphlpapi : Library {
    fun NotifyRouteChange(pHandle: PointerByReference?, pOverlapped: Pointer?): Int
    fun CancelIPChangeNotify(pOverlapped: Pointer?): Boolean

    companion object {
        val INSTANCE: WindowsRouteMonitorIphlpapi by lazy {
            Native.load("iphlpapi", WindowsRouteMonitorIphlpapi::class.java)
        }
    }
}

class WindowsRouteMonitor(
    private val tunDevice: TunDevice? = null
) : RouteMonitor {

    companion object {
        private const val WAIT_OBJECT_0 = 0
        private const val WAIT_TIMEOUT = 0x102
    }

    private val logger = LoggerFactory.getLogger(WindowsRouteMonitor::class.java)
    private val isRunning = AtomicBoolean(false)
    private var monitorThread: Thread? = null
    private var eventHandle: WinNT.HANDLE? = null
    private var overlapped: WinBase.OVERLAPPED? = null

    override fun start(onRouteChange: () -> Unit) {
        if (!isRunning.compareAndSet(false, true)) return

        val hEvent = Kernel32.INSTANCE.CreateEvent(null, true, false, null)
        eventHandle = hEvent

        val ov = WinBase.OVERLAPPED()
        ov.hEvent = hEvent
        overlapped = ov

        monitorThread = thread(isDaemon = true, name = "WhiteRTC-WindowsRouteMonitor") {
            logger.info("Started Windows route change monitor thread.")
            while (isRunning.get()) {
                val rc = WindowsRouteMonitorIphlpapi.INSTANCE.NotifyRouteChange(null, ov.pointer)
                // rc == 0 means synchronous completion, ERROR_IO_PENDING (997) means asynchronous wait
                if (rc != 0 && rc != 997) {
                    logger.warn("NotifyRouteChange returned unexpected error code: $rc. Waiting 2s...")
                    try {
                        Thread.sleep(2000)
                    } catch (_: InterruptedException) {
                        break
                    }
                    continue
                }

                while (isRunning.get()) {
                    val waitRes = Kernel32.INSTANCE.WaitForSingleObject(hEvent, 1000)
                    if (waitRes == WAIT_OBJECT_0) {
                        Kernel32.INSTANCE.ResetEvent(hEvent)
                        // Allow network stack / DHCP 500ms to settle
                        try {
                            Thread.sleep(500)
                        } catch (_: InterruptedException) {
                            break
                        }
                        if (!isRunning.get()) break

                        val changed = (tunDevice as? WindowsTunDevice)?.handleUnderlayChange() ?: true
                        if (changed) {
                            logger.info("Physical underlay route changed. Triggering reconnect callback...")
                            try {
                                onRouteChange()
                            } catch (e: Throwable) {
                                logger.warn("Error in route change callback: ${e.message}")
                            }
                        } else {
                            logger.debug("Routing table change ignored (underlay gateway unchanged).")
                        }
                        break // Break inner wait loop to re-arm NotifyRouteChange
                    } else if (waitRes == WAIT_TIMEOUT) {
                        // Keep waiting or exit if cancelled
                        continue
                    } else {
                        // Error on handle wait
                        break
                    }
                }
            }
            logger.info("Windows route change monitor thread exited.")
        }
    }

    override fun close() {
        if (isRunning.compareAndSet(true, false)) {
            overlapped?.let { ov ->
                runCatching { WindowsRouteMonitorIphlpapi.INSTANCE.CancelIPChangeNotify(ov.pointer) }
            }
            eventHandle?.let { h ->
                runCatching { Kernel32.INSTANCE.CloseHandle(h) }
            }
            monitorThread = null
        }
    }
}
