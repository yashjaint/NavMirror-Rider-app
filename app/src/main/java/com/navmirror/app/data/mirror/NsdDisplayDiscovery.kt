package com.navmirror.app.data.mirror

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.navmirror.domain.model.DisplayInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Abstraction over local-network display discovery & service advertisement. */
interface DisplayDiscoveryBridge {
    val discoveredDisplays: StateFlow<List<DisplayInfo>>
    fun registerService(displayName: String, port: Int, widthPx: Int, heightPx: Int)
    fun unregisterService()
    fun startDiscovery()
    fun stopDiscovery()
}

/**
 * Manages mDNS / Android Network Service Discovery (_navmirror._tcp.)
 * for zero-config secondary display advertising and discovery on local Wi-Fi/Hotspot.
 */
@Singleton
class NsdDisplayDiscovery @Inject constructor(
    @ApplicationContext private val context: Context,
) : DisplayDiscoveryBridge {
    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val resolveQueue = ConcurrentLinkedQueue<NsdServiceInfo>()
    private val isResolving = AtomicBoolean(false)

    private val _discoveredDisplays = MutableStateFlow<List<DisplayInfo>>(emptyList())
    override val discoveredDisplays: StateFlow<List<DisplayInfo>> = _discoveredDisplays.asStateFlow()

    override fun registerService(
        displayName: String,
        port: Int,
        widthPx: Int,
        heightPx: Int,
    ) {
        val manager = nsdManager ?: return
        unregisterService()
        acquireMulticastLock()

        val safeName = "NavMirror-${displayName.take(18)}-${port}"
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = safeName
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("deviceName", displayName)
            setAttribute("protocolVersion", "1")
            setAttribute("widthPx", widthPx.toString())
            setAttribute("heightPx", heightPx.toString())
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(arg0: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }

        registrationListener = listener
        runCatching {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    override fun unregisterService() {
        val manager = nsdManager ?: return
        registrationListener?.let { listener ->
            runCatching { manager.unregisterService(listener) }
        }
        registrationListener = null
        releaseMulticastLock()
    }

    override fun startDiscovery() {
        val manager = nsdManager ?: return
        stopDiscovery()
        acquireMulticastLock()
        _discoveredDisplays.value = emptyList()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_navmirror._tcp")) return
                resolveQueue.offer(serviceInfo)
                drainResolveQueue()
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _discoveredDisplays.update { list ->
                    list.filterNot { it.id == serviceInfo.serviceName }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }

        discoveryListener = listener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    override fun stopDiscovery() {
        val manager = nsdManager ?: return
        discoveryListener?.let { listener ->
            runCatching { manager.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        resolveQueue.clear()
        isResolving.set(false)
        releaseMulticastLock()
    }

    @Suppress("DEPRECATION")
    private fun drainResolveQueue() {
        val manager = nsdManager ?: return
        if (!isResolving.compareAndSet(false, true)) return

        val next = resolveQueue.poll()
        if (next == null) {
            isResolving.set(false)
            return
        }

        runCatching {
            manager.resolveService(
                next,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        isResolving.set(false)
                        drainResolveQueue()
                    }

                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val hostAddress = resolved.host?.hostAddress
                        val port = resolved.port
                        if (!hostAddress.isNullOrBlank() && port > 0) {
                            val attrs = resolved.attributes
                            val name = attrs["deviceName"]?.decodeToString()
                                ?: resolved.serviceName
                            val width = attrs["widthPx"]?.decodeToString()?.toIntOrNull() ?: 0
                            val height = attrs["heightPx"]?.decodeToString()?.toIntOrNull() ?: 0

                            val item = DisplayInfo(
                                id = resolved.serviceName,
                                name = name,
                                host = hostAddress,
                                port = port,
                                widthPx = width,
                                heightPx = height,
                                isManual = false,
                            )
                            _discoveredDisplays.update { current ->
                                (current.filterNot { it.id == item.id } + item)
                                    .sortedBy { it.name }
                            }
                        }
                        isResolving.set(false)
                        drainResolveQueue()
                    }
                },
            )
        }.onFailure {
            isResolving.set(false)
        }
    }

    private fun acquireMulticastLock() {
        if (multicastLock?.isHeld == true) return
        runCatching {
            multicastLock = wifiManager?.createMulticastLock("navmirror_nsd_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        multicastLock = null
    }

    companion object {
        const val SERVICE_TYPE = "_navmirror._tcp."

        fun defaultDeviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    }
}
